-- NunuLo functional test: walks the whole life of a sighting, a local name, an expert application and a library
-- entry as a citizen, an expert and an admin, and compares what each step returns with what it should return.
-- The steps run in order and build on each other. Everything happens inside a sub-transaction that is always
-- rolled back, and the steps change only rows they created (and the test citizen's own name), so no real data or push is affected.
-- Run in the Supabase SQL editor (as postgres). Replace the three UUIDs with the citizen, admin and expert accounts.
-- Result: one row per step; "ok" is true when the actual result starts with the expected one.

create or replace function pg_temp.run_steps(p_steps text[][]) returns table(step text, who text, expected text, actual text, ok boolean)
language plpgsql as $$
declare
  i int; v text; uid text; out_rows text[][] := '{}';
begin
  begin
    for i in 1 .. array_length(p_steps, 1) loop
      uid := case p_steps[i][2] when 'citizen' then '3c6ff016-a3b0-4503-a466-fa3b8c7acfbd'
                                when 'admin'   then 'e634f4fb-3d95-4cb7-8ebd-a79c85c72d46'
                                when 'expert'  then '611ea26b-a4ac-4a8c-90a2-27a4ed78bf55' end;
      begin
        perform set_config('request.jwt.claims', json_build_object('sub', uid, 'role', 'authenticated')::text, true);
        perform set_config('role', case when uid is null then 'anon' else 'authenticated' end, true);
        -- {keep s} remembers the new row's id under the letter s; {s} reads it back in a later step.
        execute regexp_replace(regexp_replace(p_steps[i][4],
          '\{keep (\w)\}', 'left(set_config(''t.\1'',id::text,true),0)', 'g'),
          '\{(\w)\}', 'current_setting(''t.\1'')::bigint', 'g') into v;
        v := coalesce(v, 'null');
      exception when others then v := 'ERROR ' || sqlerrm;
      end;
      perform set_config('role', 'postgres', true);
      out_rows := out_rows || array[[p_steps[i][1], p_steps[i][2], p_steps[i][3], left(v, 120)]];
    end loop;
    raise exception '__undo__';
  exception when others then
    if sqlerrm <> '__undo__' then raise; end if;
  end;
  for i in 1 .. array_length(out_rows, 1) loop
    step := out_rows[i][1]; who := out_rows[i][2]; expected := out_rows[i][3]; actual := out_rows[i][4];
    ok := case when expected = '' then actual = '' else starts_with(actual, expected) end; -- '' = a call that returns nothing and succeeds
    return next;
  end loop;
end $$;

-- Inserts sightings one statement at a time, because the daily-limit trigger only sees rows from earlier statements.
-- Returns the error text when the limit stops it, or 'no error' if all 31 inserts succeed (the limit is broken).
create or replace function pg_temp.limit_probe(p_uid text) returns text
language plpgsql as $$
declare k int; msg text := 'no error';
begin
  begin
    perform set_config('request.jwt.claims', json_build_object('sub', p_uid, 'role', 'authenticated')::text, true);
    perform set_config('role', 'authenticated', true);
    for k in 1 .. 31 loop
      insert into public.sightings(user_id, image_path) values (p_uid::uuid, p_uid || '/T' || k);
    end loop;
    raise exception '__undo__';
  exception when others then
    if sqlerrm <> '__undo__' then msg := 'ERROR ' || sqlerrm; end if;
  end;
  return msg;
end $$;

select * from pg_temp.run_steps(array[
 ['S00 remember starting points','citizen','ok',$q$select 'ok'||left(set_config('t.b',(select reputation_points from public.my_progress())::text,true),0)$q$],
 ['S01 send a camera sighting','citizen','pending/5.912345',$q$with i as (insert into public.sightings(user_id,plant_id,image_path,location_name,latitude,longitude,context_image_path,photo_source,location_source,blur_location,habitat) values(auth.uid(),3,auth.uid()||'/TEST.jpg','TEST place',5.912345,116.123456,auth.uid()||'/TESTc.jpg','camera','gps_at_capture',true,'forest') returning *) select status||'/'||latitude||{keep s} from i$q$],
 ['S02 +10 points','citizen','10',$q$select ((select reputation_points from public.my_progress())-current_setting('t.b')::int)::text$q$],
 ['S03 first badge earned','citizen','1',$q$select count(*)::text from public.user_badges b where b.badge_id=1$q$],
 ['S04 in the expert queue','expert','1',$q$select count(*)::text from public.sightings where status='pending' and user_id<>auth.uid() and id={s}$q$],
 ['S05 expert is notified','expert','1',$q$select count(*)::text from public.notifications where message like '%TEST place'$q$],
 ['S06 admin sees it too','admin','1',$q$select count(*)::text from public.sightings where id={s}$q$],
 ['S07 admin cannot review','admin','ERROR Only a credentialed expert',$q$select public.review_sighting({s},'confirmed',3,null,null,true)::text$q$],
 ['S08 citizen cannot review','citizen','ERROR Only a credentialed expert',$q$select public.review_sighting({s},'confirmed',3,null,null,true)::text$q$],
 ['S09 retake needs a reason','expert','ERROR A reason is required',$q$select public.review_sighting({s},'retake_requested',null,'  ')::text$q$],
 ['S10 unknown decision refused','expert','ERROR Invalid decision',$q$select public.review_sighting({s},'maybe',3,'x')::text$q$],
 ['S11 ask for a retake','expert','',$q$select public.review_sighting({s},'retake_requested',null,'TEST blurry')::text$q$],
 ['S12 citizen sees retake + reason','citizen','retake_requested/TEST blurry',$q$select (select status from public.sightings where id={s})||'/'||(select feedback from public.my_sighting_reviews() where sighting_id={s})$q$],
 ['S13 resubmit into another folder','citizen','ERROR Photo must be uploaded to your own folder',$q$select public.resubmit_sighting_photos({s},'evil/a.jpg','evil/b.jpg')::text$q$],
 ['S14 resubmit new photos','citizen','',$q$select public.resubmit_sighting_photos({s},auth.uid()||'/TEST2.jpg',auth.uid()||'/TEST2c.jpg')::text$q$],
 ['S15 back in the queue','expert','pending/TEST2.jpg',$q$select status||'/'||split_part(image_path,'/',2) from public.sightings where id={s}$q$],
 ['S16 confirm must say wild or not','expert','ERROR Say whether',$q$select public.review_sighting({s},'confirmed',3)::text$q$],
 ['S17 confirm as wild','expert','',$q$select public.review_sighting({s},'confirmed',3,null,null,true)::text$q$],
 ['S18 +50 points (60 in all)','citizen','60',$q$select ((select reputation_points from public.my_progress())-current_setting('t.b')::int)::text$q$],
 ['S19 on the public map, blurred','anon','5.9/116.1/true',$q$select latitude||'/'||longitude||'/'||is_blurred from public.public_sightings() where sighting_id={s}$q$],
 ['S20 place name hidden when blurred','anon','hidden',$q$select coalesce(location_name,'hidden') from public.public_sightings() where sighting_id={s}$q$],
 ['S21 cannot be reviewed twice','expert','ERROR Sighting is not pending',$q$select public.review_sighting({s},'rejected',null,'x')::text$q$],
 ['S22 cannot withdraw a confirmed one','citizen','ERROR Only your own pending',$q$select public.withdraw_sighting({s})$q$],
 ['S23 on the leaderboard','citizen','true/1',$q$select (user_id=auth.uid())||'/'||confirmed_sightings from public.leaderboard(10) where user_id is not null$q$],
 ['S24 in the research export','admin','5.9/true',$q$select latitude||'/'||is_wild from public.export_confirmed_sightings() where sighting_id={s}$q$],
 ['S25 counted in analytics','admin','true',$q$select ((public.admin_analytics()->'by_status'->>'confirmed')::int=(select count(*) from public.sightings where status='confirmed'))::text$q$],
 ['S26 reject takes the points back: send','citizen','pending',$q$with i as (insert into public.sightings(user_id,plant_id,image_path,location_name) values(auth.uid(),3,auth.uid()||'/TEST.jpg','TEST place') returning *) select status||{keep x} from i$q$],
 ['S27 gallery photo keeps no location','citizen','none',$q$select location_source from public.sightings where id={x}$q$],
 ['S28 cannot be wild without evidence','expert','ERROR This sighting cannot be confirmed as wild',$q$select public.review_sighting({x},'confirmed',3,null,null,true)::text$q$],
 ['S29 reject','expert','',$q$select public.review_sighting({x},'rejected',null,'TEST not a plant')::text$q$],
 ['S30 points back to 60','citizen','60',$q$select ((select reputation_points from public.my_progress())-current_setting('t.b')::int)::text$q$],
 ['S31 withdraw: send','citizen','pending',$q$with i as (insert into public.sightings(user_id,plant_id,image_path,location_name) values(auth.uid(),3,auth.uid()||'/TEST.jpg','TEST place') returning *) select status||{keep x} from i$q$],
 ['S32 somebody else cannot withdraw it','expert','ERROR Only your own pending',$q$select public.withdraw_sighting({x})$q$],
 ['S33 withdraw own pending','citizen','9113c169-4df5-4b4b-8d14-7590886e4fb8/TEST.jpg',$q$select public.withdraw_sighting({x})$q$],
 ['S34 gone, points back to 60','citizen','0/60',$q$select (select count(*) from public.sightings where id={x})||'/'||((select reputation_points from public.my_progress())-current_setting('t.b')::int)::text$q$],
 ['S35 photo in another folder','citizen','ERROR Photo must be uploaded',$q$insert into public.sightings(user_id,image_path) values(auth.uid(),'evil/x.jpg') returning id::text$q$],
 ['S36 31st sighting in a day is refused','citizen','ERROR Daily sighting limit',$q$select pg_temp.limit_probe(auth.uid()::text)$q$],
 ['O01 an expert sends their own','expert','pending',$q$with i as (insert into public.sightings(user_id,plant_id,image_path,location_name) values(auth.uid(),3,auth.uid()||'/TEST.jpg','TEST own') returning *) select status||{keep x} from i$q$],
 ['O02 the queue query leaves it out','expert','0',$q$select count(*)::text from public.sightings where status='pending' and user_id<>auth.uid() and id={x}$q$],
 ['O03 the admin sees it','admin','1',$q$select count(*)::text from public.sightings where status='pending' and user_id<>auth.uid() and id={x}$q$],
 ['O04 the server refuses self-review','expert','ERROR You cannot review your own',$q$select public.review_sighting({x},'confirmed',3,null,null,false)::text$q$],
 ['O05 own claim','expert','unverified',$q$with i as (insert into public.community_claims(plant_id,sighting_id,submitted_by,claim_text,consent_given) values(3,{x},auth.uid(),'TEST',false) returning *) select label||{keep c} from i$q$],
 ['O06 cannot label own claim','expert','ERROR Claim not found or own',$q$select public.label_claim({c},'rejected')::text$q$],
 ['N01 empty local name','citizen','ERROR new row',$q$with i as (insert into public.name_variants(plant_id,submitted_by,local_name,source_person,consent_given) values(3,auth.uid(),'','TEST person',false) returning *) select status||{keep n} from i$q$],
 ['N02 81-character local name','citizen','ERROR new row',$q$with i as (insert into public.name_variants(plant_id,submitted_by,local_name,source_person,consent_given) values(3,auth.uid(),repeat('a',81),'TEST person',false) returning *) select status||{keep n} from i$q$],
 ['N03 80-character local name','citizen','pending',$q$with i as (insert into public.name_variants(plant_id,submitted_by,local_name,source_person,consent_given) values(3,auth.uid(),repeat('a',80),'TEST person',false) returning *) select status||{keep n} from i$q$],
 ['N04 not public while pending','anon','0',$q$select count(*)::text from public.public_name_variants() where local_name=repeat('a',80)$q$],
 ['N05 admin cannot approve','admin','ERROR Only a credentialed',$q$select public.review_name_variant({n},'approved')::text$q$],
 ['N06 unknown status','expert','ERROR Invalid status',$q$select public.review_name_variant({n},'x')::text$q$],
 ['N07 expert approves','expert','',$q$select public.review_name_variant({n},'approved')::text$q$],
 ['N08 public, person hidden (no consent)','anon','hidden',$q$select coalesce(source_person,'hidden') from public.public_name_variants() where local_name=repeat('a',80)$q$],
 ['N09 1001-character claim','citizen','ERROR new row',$q$with i as (insert into public.community_claims(plant_id,submitted_by,claim_text,consent_given) values(3,auth.uid(),repeat('a',1001),false) returning *) select label||{keep c} from i$q$],
 ['N10 claim','citizen','unverified',$q$with i as (insert into public.community_claims(plant_id,submitted_by,claim_text,consent_given) values(3,auth.uid(),'TEST claim',false) returning *) select label||{keep c} from i$q$],
 ['N11 expert labels it','expert','',$q$select public.label_claim({c},'needs_research')::text$q$],
 ['N12 contributor sees the label','citizen','needs_research',$q$select label from public.community_claims where id={c}$q$],
 ['N13 citizen cannot delete it','citizen','ERROR Only experts',$q$select public.delete_community_item('claim',{c})::text$q$],
 ['N14 expert deletes it','expert','',$q$select public.delete_community_item('claim',{c})::text$q$],
 ['A01 blank name','citizen','ERROR Full name',$q$select public.submit_expert_application('Dr','  ','PhD','UMS',null,null)::text$q$],
 ['A02 31-character title','citizen','ERROR new row',$q$select public.submit_expert_application(repeat('a',31),'TEST Jane','PhD','UMS',null,null)::text$q$],
 ['A03 501-character proof','citizen','ERROR new row',$q$select public.submit_expert_application('Dr','TEST Jane','PhD','UMS',null,repeat('a',501))::text$q$],
 ['A04 valid application','citizen','',$q$select public.submit_expert_application('Dr','TEST Jane','PhD','UMS',null,null)::text$q$],
 ['A05 admin is notified','admin','1',$q$select count(*)::text from public.notifications where message like 'TEST Jane%'$q$],
 ['A06 expert cannot decide','expert','ERROR Only admins',$q$select public.decide_expert_application('3c6ff016-a3b0-4503-a466-fa3b8c7acfbd',true,'x')::text$q$],
 ['A07 decision needs a note','admin','ERROR Say how',$q$select public.decide_expert_application('3c6ff016-a3b0-4503-a466-fa3b8c7acfbd',true,' ')::text$q$],
 ['A08 501-character note','admin','ERROR new row',$q$select public.decide_expert_application('3c6ff016-a3b0-4503-a466-fa3b8c7acfbd',true,repeat('a',501))::text$q$],
 ['A09 approve','admin','',$q$select public.decide_expert_application('3c6ff016-a3b0-4503-a466-fa3b8c7acfbd',true,'TEST checked')::text$q$],
 ['A10 now an expert and told so','citizen','true/1',$q$select public.is_expert_or_admin()||'/'||(select count(*) from public.notifications where title='Expert application approved')$q$],
 ['A11 the new expert can review the other experts sighting','citizen','',$q$select public.review_sighting({x},'confirmed',3,null,null,false)::text$q$],
 ['A12 own role cannot be changed','admin','ERROR You cannot change your own role',$q$select public.set_user_role(auth.uid(),'citizen')::text$q$],
 ['A13 back to citizen','admin','',$q$select public.set_user_role('3c6ff016-a3b0-4503-a466-fa3b8c7acfbd','citizen')::text$q$],
 ['A14 revoked at once','citizen','false/revoked',$q$select public.is_expert_or_admin()||'/'||(select status from public.expert_profiles)$q$],
 ['A15 cannot re-apply after revoke','citizen','ERROR This application has already',$q$select public.submit_expert_application('Dr','TEST Jane','PhD','UMS',null,null)::text$q$],
 ['L01 citizen cannot add a plant','citizen','ERROR new row',$q$insert into public.verified_plants(local_name,scientific_name,category) values('T','Testus t','Herb') returning id::text$q$],
 ['L02 unknown category','expert','ERROR new row',$q$insert into public.verified_plants(local_name,scientific_name,category) values('T','Testus t','Rock') returning id::text$q$],
 ['L03 expert adds a plant','expert','ok',$q$with i as (insert into public.verified_plants(local_name,scientific_name,category) values('TEST','Testus testus','Herb') returning *) select 'ok'||{keep p} from i$q$],
 ['L04 duplicate scientific name','expert','ERROR duplicate key',$q$insert into public.verified_plants(local_name,scientific_name,category) values('TEST','Testus testus','Herb') returning id::text$q$],
 ['L05 admin cannot sign off','admin','ERROR Only a credentialed',$q$select public.sign_off_plant({p},null)::text$q$],
 ['L06 expert signs off','expert','',$q$select public.sign_off_plant({p},null)::text$q$],
 ['L07 shown as a demo review','anon','true',$q$select is_demo::text from public.public_plant_reviews() where plant_id={p}$q$],
 ['L08 an edit clears the sign-off','expert','cleared',$q$update public.verified_plants set warnings='x' where id={p} returning coalesce(reviewed_by::text,'cleared')$q$],
 ['L09 expert cannot delete it','expert','ERROR Only admins',$q$select public.delete_plant({p})::text$q$],
 ['L10 a plant with sightings: send one','citizen','pending',$q$insert into public.sightings(user_id,plant_id,image_path) values(auth.uid(),{p},auth.uid()||'/TEST.jpg') returning status$q$],
 ['L11 a used plant cannot be deleted','admin','ERROR This plant has sightings',$q$select public.delete_plant({p})::text$q$],
 ['L12 the sighting is withdrawn','citizen','9113c169-4df5-4b4b-8d14-7590886e4fb8/TEST.jpg',$q$select public.withdraw_sighting((select id from public.sightings where user_id=auth.uid() and plant_id={p}))$q$],
 ['L13 admin deletes it','admin','',$q$select public.delete_plant({p})::text$q$],
 ['W01 rename','citizen','TEST name',$q$update public.profiles set display_name='TEST name' where id=auth.uid() returning display_name$q$],
 ['W02 empty name','citizen','ERROR new row',$q$update public.profiles set display_name='' where id=auth.uid() returning display_name$q$],
 ['W03 61-character name','citizen','ERROR new row',$q$update public.profiles set display_name=repeat('a',61) where id=auth.uid() returning display_name$q$],
 ['W04 bookmark with a note','citizen','TEST note',$q$insert into public.saved_items(user_id,plant_id,note_text) values(auth.uid(),3,'TEST note') on conflict(user_id,plant_id) do update set note_text=excluded.note_text returning note_text$q$],
 ['W05 same bookmark again updates it','citizen','TEST 2',$q$insert into public.saved_items(user_id,plant_id,note_text) values(auth.uid(),3,'TEST 2') on conflict(user_id,plant_id) do update set note_text=excluded.note_text returning note_text$q$],
 ['W06 1001-character note','citizen','ERROR',$q$update public.saved_items set note_text=repeat('a',1001) where user_id=auth.uid() returning 'saved'$q$],
 ['W07 private to its owner','expert','0',$q$select count(*)::text from public.saved_items where note_text like 'TEST%'$q$],
 ['W08 blank search','citizen','ERROR new row',$q$insert into public.search_history(user_id,query) values(auth.uid(),'') returning query$q$],
 ['W09 guest has no progress','anon','ERROR permission denied',$q$select count(*)::text from public.my_progress()$q$],
 ['Q01 guest cannot identify','anon','ERROR',$q$select public.use_identify_quota(20)::text$q$],
 ['Q02 21st identification','citizen','ERROR Daily identification limit',$q$select string_agg(public.use_identify_quota(20)::text,',') from generate_series(1,21)$q$],
 ['Q03 citizen sees no analytics','citizen','ERROR Only admins',$q$select public.admin_analytics()::text$q$],
 ['Q04 citizen cannot export','citizen','ERROR Only admins',$q$select count(*)::text from public.export_confirmed_sightings()$q$],
 ['M01 mark notifications read','citizen','true',$q$with u as (update public.notifications set is_read=true where not is_read and created_at=now() returning is_read) select bool_and(is_read)::text from u$q$],
 ['M02 clear notifications','citizen','cleared',$q$with d as (delete from public.notifications where user_id=auth.uid() and created_at=now() returning 1) select case when count(*)>0 then 'cleared' else 'nothing' end from d$q$]
]);

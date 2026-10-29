package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import my.ums.nunulo.data.remote.NotificationRow

// Repository layer: reads and clears the signed-in user's in-app notifications (Supabase `notifications` table).
// Used by the Notifications screen and the unread badge.

/**
 * In-app notifications written by the database when an expert reviews a sighting.
 * Row-level security on `notifications` limits every query here to the signed-in user's own rows,
 * so no user id filter is needed in the app.
 */
class NotificationRepository(private val supabase: SupabaseClient) {
    suspend fun list(): Result<List<NotificationRow>> = runCatching {
        supabase.from("notifications").select { order("created_at", Order.DESCENDING) }.decodeList<NotificationRow>()
    }

    /** Unread notifications for the badge (row-level security limits it to the signed-in user). */
    suspend fun unreadCount(): Result<Int> = runCatching {
        supabase.from("notifications").select { filter { eq("is_read", false) } }.decodeList<NotificationRow>().size
    }

    suspend fun delete(id: Long): Result<Unit> = runCatching {
        supabase.from("notifications").delete { filter { eq("id", id) } }
    }

    suspend fun clearAll(): Result<Unit> = runCatching {
        // "id > 0" matches every row; row-level security limits this to the signed-in user's own notifications.
        supabase.from("notifications").delete { filter { gt("id", 0) } }
    }

    suspend fun markAllRead(): Result<Unit> = runCatching {
        supabase.from("notifications").update({ set("is_read", true) }) { filter { eq("is_read", false) } }
    }
}

package my.ums.nunulo.ui.sightings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.FieldLimits
import my.ums.nunulo.data.repository.SightingDraft
import my.ums.nunulo.data.repository.SightingRepository
import java.io.File

// ViewModel for "Log a sighting". It holds which step the user is on and what they have entered, and saves the
// finished sighting into the phone's upload queue. The rules that decide whether a step is complete live in
// LogSightingRules.kt.

/**
 * State for logging one sighting from [draft] (the plant photo, where and how it was taken, and the AI result).
 * Text fields are cut to [FieldLimits] as the user types. Those limits are the same numbers the database checks,
 * so a queued sighting can never be rejected later for being too long, after the user has already left the screen.
 */
class LogSightingViewModel(
    val draft: SightingDraft,
    private val sightings: SightingRepository,
) : ViewModel() {
    var step by mutableStateOf(LogStep.PHOTOS)
        private set

    /** Blur is on by default (privacy first): the public map shows a rough area, not the exact spot. */
    var form by mutableStateOf(
        LogForm(
            contextPhoto = null, habitat = null, blur = true,
            localName = draft.plant?.localName.orEmpty(), district = "", sourcePerson = "", consent = false, claim = "",
        )
    )
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    /** Why Continue (or Send) is disabled on the current step, or null when it is enabled. */
    val blocked: String? get() = blockReason(step, form)

    /** True when this sighting could reach the map if an expert confirms it is wild. */
    val canBeMapped: Boolean get() = willBeMapped(draft.photoSource, draft.fix, form.habitat)

    /** True once the user has added anything, so leaving the flow asks first. */
    val hasEntries: Boolean
        get() = form.contextPhoto != null || form.habitat != null || form.district.isNotBlank() ||
            form.shareUse || form.sourcePerson.isNotBlank() || form.claim.isNotBlank()

    fun setContextPhoto(photo: File) { form = form.copy(contextPhoto = photo) }
    fun setHabitat(value: String) { form = form.copy(habitat = value) }
    fun setBlur(value: Boolean) { form = form.copy(blur = value) }
    fun setDistrict(value: String) { form = form.copy(district = value.take(FieldLimits.DISTRICT)) }
    fun setLocalName(value: String) { form = form.copy(localName = value.take(FieldLimits.LOCAL_NAME)) }
    fun setSourcePerson(value: String) { form = form.copy(sourcePerson = value.take(FieldLimits.SOURCE_PERSON)) }
    fun setConsent(value: Boolean) { form = form.copy(consent = value) }
    fun setClaim(value: String) { form = form.copy(claim = value.take(FieldLimits.CLAIM)) }
    fun setShareUse(value: Boolean) { form = form.copy(shareUse = value) }
    fun setUseSource(value: UseSource) { form = form.copy(useSource = value) }

    /** Moves to the next step, if the current one is complete. */
    fun next() {
        if (blocked != null) return
        step = LogStep.entries.getOrElse(step.ordinal + 1) { step }
    }

    /** Goes back one step. Returns false on the first step, where "back" means leaving the flow. */
    fun back(): Boolean {
        if (step == LogStep.PHOTOS) return false
        step = LogStep.entries[step.ordinal - 1]
        return true
    }

    /** Jumps straight to [target] (used by the edit shortcuts on the Send step). */
    fun goTo(target: LogStep) { step = target }

    /**
     * Saves the sighting to the offline queue, then calls [onDone]. The upload worker sends it when the phone is
     * online. Every step is checked again first, so nothing incomplete can be sent.
     */
    fun send(onDone: () -> Unit) {
        if (saving) return // a double tap must not queue the sighting twice
        error = blockReason(LogStep.SEND, form)
        if (error != null) return
        saving = true
        viewModelScope.launch {
            runCatching {
                sightings.queue(
                    draft = draft,
                    contextPhoto = form.contextPhoto,
                    habitat = form.habitat,
                    blurLocation = form.blur,
                    localName = localNameToSuggest(form.localName, draft.plant?.localName),
                    district = form.district,
                    sourcePerson = sourcePersonToSend(form),
                    consentGiven = form.consent && sourcePersonToSend(form).isNotEmpty(),
                    claimText = claimToSend(form),
                )
            }.onSuccess { onDone() }
                .onFailure { error = "Could not save the sighting on this phone." }
            saving = false
        }
    }
}

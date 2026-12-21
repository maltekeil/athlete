package malteish.athlete.ui.health

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.*
import malteish.athlete.data.AppDatabase
import malteish.athlete.health.*

internal data class Entered(
    val value: String = "",
    val id: String = UUID.randomUUID().toString(),
    val included: Boolean = true,
    val note: String = "",
    val device: String = "",
    val time: Long? = null,
) {
    fun parsed() = value.asNumber()?.let { Attempt(it, included, id, time, note, device) }
}

internal data class SiteForm(val site: Site, val entries: List<Entered> = listOf(Entered()), val selected: String? = null) {
    fun update(index: Int, new: Entered) = copy(
        entries = entries.toMutableList().apply { set(index, new) },
        selected = selected?.takeUnless { it == new.id && (!new.included || new.value.isBlank()) },
    )

    fun trials(): Trials? {
        val attempts = entries.filter { it.value.isNotBlank() }.map { entry ->
            val attempt = entry.parsed() ?: return null
            val v = attempt.value
            if ((site.area in Area.scale && v < 0) || (site.area == Area.WEIGHT && v <= 0) ||
                (site.area == Area.FAT && v > 100) || (site.unit == "mm" && v < 0) || kotlin.math.abs(v) > 1e9) return null
            attempt
        }
        return Trials(site, attempts, selected)
    }
}

internal class SessionForm(val previous: BodySession?, sites: List<Site>, val templateId: String? = null) {
    val id = previous?.id ?: UUID.randomUUID().toString()
    val zone = ZoneId.of(previous?.zoneId ?: ZoneId.systemDefault().id)
    private val current = (previous?.time?.let(Instant::ofEpochMilli) ?: Instant.now()).atZone(zone)
    var day by mutableStateOf(current.toLocalDate().toString())
    var time by mutableStateOf(current.toLocalTime().withNano(0).toString())
    var fields by mutableStateOf(previous?.trials?.map { trial ->
        val attempts = trial.attempts.map { Entered(it.value.toString(), it.id, it.included, it.note, it.device, it.time) }
        SiteForm(trial.site, attempts.ifEmpty { listOf(Entered()) }, trial.selected)
    } ?: sites.map(::SiteForm))
    private val initialFields = fields
    val changed get() = fields != initialFields || day != current.toLocalDate().toString() ||
        time != current.toLocalTime().withNano(0).toString()
    val instant get() = runCatching {
        val local = LocalDateTime.of(LocalDate.parse(day), LocalTime.parse(time))
        require(local.year in 1900..9999)
        require(zone.rules.getValidOffsets(local).isNotEmpty())
        // Keep the original millisecond and offset for corrections during the repeated hour.
        if (previous != null && local == current.toLocalDateTime().withNano(0)) previous.time
        else ZonedDateTime.ofLocal(local, zone, current.offset).toInstant().toEpochMilli()
    }.getOrNull()
    fun replace(index: Int, field: SiteForm) {
        fields = fields.toMutableList().apply { set(index, field) }
    }
    fun accepts(site: Site): Boolean = fields.none {
        (site.area in Area.scale && it.site.area == site.area) || it.site.id == site.id ||
            (it.site.label == site.label && it.site.unit == site.unit)
    }
    fun session(draft: Boolean): BodySession? {
        val timestamp = instant ?: return null
        val trials = fields.map { it.trials() ?: return null }
        if (trials.isEmpty() || (!draft && trials.all { it.attempts.isEmpty() })) return null
        return BodySession(timestamp, zone.id, trials, id, draft, false, System.currentTimeMillis())
    }
}

@HiltViewModel
class MeasurementsViewModel @Inject constructor(database: AppDatabase) : ViewModel() {
    private val dao = database.healthDao()
    var log by mutableStateOf<BodyLog?>(null)
        private set
    private var version: Long? = null
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    internal var form by mutableStateOf<SessionForm?>(null)

    init { load() }

    fun load() {
        if (busy) return
        busy = true
        failed = false
        viewModelScope.launch {
            try {
                val (stamp, book) = withContext(Dispatchers.IO) {
                    val previous = dao.fileVersion(Origins.LOCAL)
                    previous to ((dao.document(Origins.LOCAL) as? HealthDocument.Own)?.log ?: BodyLog())
                }
                version = stamp
                log = book
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally { busy = false }
        }
    }

    private fun save(book: BodyLog, close: Boolean = true) {
        if (busy) return
        busy = true
        failed = false
        val expected = version
        viewModelScope.launch {
            try {
                val stamp = withContext(Dispatchers.IO) {
                    dao.storeDocument(HealthDocument.Own(book), expected, activate = true)
                    dao.fileVersion(Origins.LOCAL)
                }
                version = stamp
                log = book
                if (close) form = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally { busy = false }
        }
    }

    fun record(session: BodySession) = save(requireNotNull(log).save(session))
    fun template(template: BodyTemplate) = save(requireNotNull(log).save(template), close = false)
}

package malteish.athlete.ui.health

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.SettingEntity
import malteish.athlete.health.*

@HiltViewModel
class HealthViewModel @Inject constructor(
    private val database: AppDatabase,
    val reader: AndroidHealth,
) : ViewModel() {
    private val dao = database.healthDao()
    val sources = dao.observeSources().map { rows -> rows.map { it.model() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val customFields = dao.customFields().map { rows -> rows.map { it.metric to it.unit } }
    val kcal = database.settingDao().observe("health.kcal").map { it == "true" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val layout = database.settingDao().observe(BodyLayout.KEY).map { BodyLayout.decode(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val refresh = MutableStateFlow(0)
    val failed = MutableStateFlow(false)

    fun energyUnit(useKcal: Boolean) = change {
        database.settingDao().put(SettingEntity("health.kcal", useKcal.toString()))
    }

    fun saveLayout(value: BodyLayout) = change {
        database.settingDao().put(SettingEntity(BodyLayout.KEY, value.encode()))
    }

    suspend fun ownSession(id: String): BodySession? = withContext(Dispatchers.IO) {
        (dao.document(Origins.LOCAL) as? HealthDocument.Own)?.log?.current?.firstOrNull { it.id == id }
    }

    fun targets(key: String) = database.settingDao().observe(key).map { Targets.decode(it) }

    fun saveTarget(key: String, previous: Targets, target: MetricTarget) = change {
        database.settingDao().putIfUnchanged(SettingEntity(key, previous.with(target).encode()),
            previous.takeIf { it.entries.isNotEmpty() }?.encode())
    }

    /** Offer a dated snapshot from the cache, never initiating a health read during a workout. */
    suspend fun priorWeight(day: LocalDate, start: Long): Reading? = withContext(Dispatchers.IO) {
        val sources = dao.sources().map { it.model() }
        if (sources.at(Area.WEIGHT, day)?.origin.isNullOrEmpty()) return@withContext null
        dao.lastObserved(Area.WEIGHT.name, Area.WEIGHT.metric, Area.WEIGHT.unit, day.toString(), start).first()?.model()
    }

    fun lastObserved(area: Area, metric: String, unit: String, day: LocalDate): Flow<Reading?> =
        dao.lastObserved(area.name, metric, unit, day.toString(), null).map { it?.model() }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch {
            failed.value = false
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.value = true
            }
        }
    }

    fun connect(source: Source, erase: String? = null) = change {
        require(erase == null || Origins.healthConnect(erase))
        dao.changeSource(source.entity(), erase)
    }

    internal suspend fun importHistory(defaults: List<Source>): HistoryResult = withContext(Dispatchers.IO) {
        val selected = dao.addMissingSources(defaults.filter { reader.granted(it.area.permission) }.map { it.entity() })
            .map { it.model() }
        readHistory(reader, selected, LocalDate.now(), reader::nutritionWindows, reader::historicalStepDays) { fetch, rows ->
            // History can span decades. Keep markers only for days with data, never for 100+ empty years.
            val now = Instant.now()
            val source = fetch.source
            val stamps = rows.map { it.date }.distinct().map {
                malteish.athlete.data.HealthReadEntity(source.area.name, source.origin, it.toString(), source.zone.id, now.toEpochMilli())
            }
            dao.replace(selected.map { it.entity() }, source.area.name, source.origin,
                fetch.period.first.toString(), fetch.period.last.toString(), rows.map { it.copy(readAt = now).entity() }, stamps)
        }
    }

    suspend fun load(sources: List<Source>, areas: Set<Area>, period: Period, today: LocalDate, show: (HealthSnapshot) -> Unit) {
        show(withContext(Dispatchers.IO) { dao.snapshot(sources, period, refreshing = true) })
        val result = withContext(Dispatchers.IO) {
            val issues = refreshHealth(reader, sources, areas, period, today) { fetch, rows ->
                dao.commit(sources, fetch, rows, Instant.now())
            }
            dao.snapshot(sources, period, issues)
        }
        show(result)
    }
}

/** Scope every refresh to this visible screen. A permission dialog, backgrounding or navigation cancels it. */
@Composable
fun rememberHealth(
    vm: HealthViewModel,
    sources: List<Source>,
    areas: Set<Area>,
    period: Period,
    today: LocalDate,
): HealthSnapshot {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val refresh by vm.refresh.collectAsState()
    var state by remember(areas, sources, period) { mutableStateOf(HealthSnapshot()) }
    LaunchedEffect(lifecycle, areas, sources, period, today, refresh) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val followDiary = Area.NUTRITION in areas && today in period &&
                Origins.healthConnect(sources.at(Area.NUTRITION, today)?.origin.orEmpty())
            while (isActive) {
                try {
                    vm.load(sources, areas, period, today) { state = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    state = state.copy(refreshing = false, issues = areas.associateWith { setOf(Problem.FAILED) })
                }
                if (!followDiary) break
                delay(60 * 60 * 1000L)
            }
        }
    }
    return state
}


@Composable
internal fun rememberToday(): LocalDate {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var date by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                val now = java.time.ZonedDateTime.now()
                date = now.toLocalDate()
                val midnight = date.plusDays(1).atStartOfDay(now.zone)
                delay(java.time.Duration.between(now, midnight).toMillis().coerceIn(1000L, 60000L))
            }
        }
    }
    return date
}

package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

internal sealed interface StepsState {
    data object Loading : StepsState
    data object Unavailable : StepsState
    data object PermissionNeeded : StepsState
    data object Failed : StepsState
    data class Week(val today: LocalDate, val totals: Map<LocalDate, Long>) : StepsState {
        val dates = Period.ending(today, 7).dates.asReversed()
    }
}

internal suspend fun loadSteps(
    available: Boolean,
    granted: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
    read: suspend (Period, ZoneId) -> Map<LocalDate, Long>,
): StepsState {
    if (!available) return StepsState.Unavailable
    if (!granted) return StepsState.PermissionNeeded
    return try {
        StepsState.Week(today, read(Period.ending(today, 7), zone))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: SecurityException) {
        StepsState.PermissionNeeded
    } catch (_: Exception) {
        StepsState.Failed
    }
}

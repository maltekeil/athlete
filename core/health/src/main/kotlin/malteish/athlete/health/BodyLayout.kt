package malteish.athlete.health

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The overview and shared day use this order. A hidden area keeps its measurements and source rules. */
@Serializable
data class BodyLayout(
    val order: List<Area> = Area.scale + Area.CUSTOM,
    val pinned: Set<Area> = emptySet(),
    val hidden: Set<Area> = emptySet(),
) {
    init {
        val all = (Area.scale + Area.CUSTOM).toSet()
        require(order.size == all.size && order.toSet() == all)
        require(all.containsAll(pinned + hidden) && pinned.intersect(hidden).isEmpty())
    }

    val sorted get() = order.sortedByDescending { it in pinned }
    val visible get() = sorted.filterNot { it in hidden }

    fun show(area: Area, show: Boolean): BodyLayout = if (show) copy(hidden = hidden - area)
        else copy(hidden = hidden + area, pinned = pinned - area)

    fun pin(area: Area): BodyLayout = if (area in pinned) copy(pinned = pinned - area)
        else copy(pinned = pinned + area, hidden = hidden - area)

    fun move(area: Area, by: Int): BodyLayout {
        require(by == 1 || by == -1)
        val items = sorted.toMutableList()
        val index = items.indexOf(area)
        val next = items.getOrNull(index + by)
        if (index < 0 || next == null || (area in pinned) != (next in pinned)) return this
        items.add(index + by, items.removeAt(index))
        return copy(order = items)
    }

    fun encode(): String = Json.encodeToString(serializer(), this)
    companion object {
        const val KEY = "health.body.layout"
        fun decode(text: String?): BodyLayout = if (text == null) BodyLayout() else Json.decodeFromString(serializer(), text)
    }
}

package fi.vladi.renovateit

import fi.vladi.renovateit.database.CalculationHistoryEntity
import fi.vladi.renovateit.tiles.RoomWetSelection

internal fun roomWetSelection(records:List<CalculationHistoryEntity>)=RoomWetSelection.from(
    records.filter{it.kind=="tiles"}.map{it.payload},
    records.filter{it.kind=="waterproofing"}.map{it.payload}
)

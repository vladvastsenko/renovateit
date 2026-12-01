package fi.vladi.renovateit

import fi.vladi.renovateit.database.CalculationHistoryEntity
import fi.vladi.renovateit.tiles.RoomWetSelection
import fi.vladi.renovateit.tiles.TileSavedCodec

// Legacy waterproofing records must not lock or invalidate grout choices.
internal fun roomWetSelection(records:List<CalculationHistoryEntity>)=RoomWetSelection.from(
    records.filter{it.kind=="tiles"}.map{record->
        runCatching{TileSavedCodec.encode(TileSavedCodec.decode(record.payload).copy(wet=null))}.getOrDefault(record.payload)
    },
    emptyList()
)

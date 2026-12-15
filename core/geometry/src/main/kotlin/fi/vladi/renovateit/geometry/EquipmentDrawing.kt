package fi.vladi.renovateit.geometry

import kotlin.math.*

/** Normalized vector symbols for generic (not manufacturer-certified) equipment.
 * The same strokes are used in plan, elevation, and printable drawings. */
data class SymbolPoint(val u:Double,val v:Double)
data class EquipmentPoint(val x:Double,val y:Double,val z:Double)
object EquipmentDrawing {
    private fun line(vararg uv:Double)=uv.toList().chunked(2).map{SymbolPoint(it[0],it[1])}
    private fun rect(x:Double=0.0,y:Double=0.0,w:Double=1.0,h:Double=1.0)=line(x,y,x+w,y,x+w,y+h,x,y+h,x,y)
    private fun oval(x:Double,y:Double,w:Double,h:Double)= (0..32).map{i->
        val angle=i*2*PI/32;SymbolPoint(x+w*(1+cos(angle))/2,y+h*(1+sin(angle))/2)
    }
    fun symbol(kind:EquipmentKind,front:Boolean):List<List<SymbolPoint>> = when(kind){
        EquipmentKind.VANITY->if(front)listOf(rect(),line(0.0,.13,1.0,.13),line(.5,.13,.5,1.0),line(.15,.26,.38,.26),line(.62,.26,.85,.26))
            else listOf(rect(),oval(.14,.20,.72,.68),oval(.46,.45,.08,.08),oval(.46,.05,.08,.08))
        EquipmentKind.TOILET->if(front)listOf(rect(.16,0.0,.68,.38),line(.05,.4,.95,.4,.86,.66,.65,.76,.65,1.0,.35,1.0,.35,.76,.14,.66,.05,.4))
            else listOf(rect(.05,0.0,.90,.30),oval(.12,.25,.76,.75),oval(.25,.39,.50,.49))
        EquipmentKind.SHOWER->if(front)listOf(rect(),line(.5,0.0,.5,1.0),line(.43,.48,.43,.58),line(.57,.48,.57,.58))
            else listOf(rect(),line(0.0,0.0,1.0,1.0),line(1.0,0.0,0.0,1.0),oval(.42,.42,.16,.16))
        EquipmentKind.WASHER,EquipmentKind.DRYER->if(front)listOf(rect(),line(0.0,.16,1.0,.16),oval(.18,.26,.64,.59),oval(.29,.36,.42,.39),oval(.75,.04,.12,.08))
            else listOf(rect(),line(.04,.87,.96,.87))
        EquipmentKind.CABINET->if(front)listOf(rect(),line(.5,0.0,.5,1.0),line(.43,.42,.43,.58),line(.57,.42,.57,.58))else listOf(rect(),line(0.0,.91,1.0,.91))
        EquipmentKind.MIRROR->if(front)listOf(rect(),rect(.04,.04,.92,.92),line(.22,.45,.45,.22),line(.55,.78,.78,.55))else listOf(rect())
        EquipmentKind.RADIATOR->listOf(rect())+(1..7).map{i->line(i/8.0,.08,i/8.0,.92)}
        EquipmentKind.SAUNA_BENCH->if(front)listOf(rect(),line(0.0,.35,1.0,.35))else listOf(rect())+(1..5).map{i->line(0.0,i/6.0,1.0,i/6.0)}
        EquipmentKind.SAUNA_HEATER->if(front)listOf(rect(),line(0.0,.24,1.0,.24))+(1..6).map{i->line(i/7.0,.27,i/7.0,.94)}
            else listOf(rect())+(0..2).flatMap{i->(0..2).map{j->oval(.08+i*.30,.08+j*.30,.22,.22)}}
        EquipmentKind.SOCKET->if(front)listOf(rect(),oval(.15,.15,.70,.70),oval(.30,.46,.10,.10),oval(.60,.46,.10,.10))else listOf(rect())
        EquipmentKind.SWITCH->if(front)listOf(rect(),rect(.19,.12,.62,.76),line(.19,.5,.81,.5))else listOf(rect())
        EquipmentKind.SOFA,EquipmentKind.ARMCHAIR->if(front)listOf(rect(),rect(.08,.38,.84,.38),line(.08,.76,.08,1.0),line(.92,.76,.92,1.0))else listOf(rect(),rect(.12,.22,.76,.70),line(.12,.22,.12,.92),line(.88,.22,.88,.92))
        EquipmentKind.BED->if(front)listOf(rect(),line(0.0,.36,1.0,.36),line(.08,.72,.08,1.0),line(.92,.72,.92,1.0))else listOf(rect(),rect(.06,.05,.41,.22),rect(.53,.05,.41,.22),rect(.06,.32,.88,.62))
        EquipmentKind.TABLE,EquipmentKind.DESK->if(front)listOf(rect(0.0,0.0,1.0,.12),line(.08,.12,.08,1.0),line(.92,.12,.92,1.0))else listOf(rect())
        EquipmentKind.CHAIR->if(front)listOf(rect(.10,0.0,.80,.52),line(.10,.52,.10,1.0),line(.90,.52,.90,1.0))else listOf(rect(),rect(.10,.20,.80,.70),line(.10,.20,.90,.20))
        EquipmentKind.FRIDGE->if(front)listOf(rect(),line(0.0,.35,1.0,.35),line(.82,.12,.82,.29),line(.82,.42,.82,.62))else listOf(rect(),line(0.0,.88,1.0,.88))
        EquipmentKind.STOVE->if(front)listOf(rect(),rect(.10,.25,.80,.55),line(.10,.13,.90,.13))else listOf(rect(),oval(.10,.10,.32,.32),oval(.58,.10,.32,.32),oval(.10,.58,.32,.32),oval(.58,.58,.32,.32))
        EquipmentKind.DISHWASHER->if(front)listOf(rect(),line(0.0,.18,1.0,.18),line(.25,.10,.75,.10))else listOf(rect(),line(0.0,.88,1.0,.88))
        EquipmentKind.BATHTUB->if(front)listOf(rect(),line(.05,.18,.95,.18))else listOf(rect(),oval(.08,.12,.84,.76),oval(.79,.44,.10,.12))
        EquipmentKind.WARDROBE->if(front)listOf(rect(),line(.5,0.0,.5,1.0),line(.43,.42,.43,.58),line(.57,.42,.57,.58))else listOf(rect(),line(0.0,.90,1.0,.90))
        EquipmentKind.CUSTOM->listOf(rect(),line(0.0,0.0,1.0,1.0),line(1.0,0.0,0.0,1.0))
    }
    fun plan(item:RoomEquipment,room:RoomPlan):List<List<SymbolPoint>> {
        val fp=item.footprint(room)?:return emptyList()
        return symbol(item.kind,false).map{stroke->stroke.map{p->
            SymbolPoint(fp[0].x+(fp[1].x-fp[0].x)*p.u+(fp[3].x-fp[0].x)*p.v,
                fp[0].y+(fp[1].y-fp[0].y)*p.u+(fp[3].y-fp[0].y)*p.v)
        }}
    }
    /** Wall drawing uses top-left origin, matching the tile layout engine. */
    fun elevation(item:RoomEquipment,room:RoomPlan,edge:Int):List<List<SymbolPoint>> {
        if(item.edge(room)!=edge||item.footprint(room)==null)return emptyList()
        return symbol(item.kind,true).map{stroke->stroke.map{p->
            SymbolPoint(item.offset+item.width*p.u,room.wallHeight-item.bottom-item.height+item.height*p.v)
        }}
    }
    /** Schematic bounding-box edges, with actual mounting elevation and depth. */
    fun volume(item:RoomEquipment,room:RoomPlan):List<List<EquipmentPoint>> {
        val fp=item.footprint(room)?:return emptyList()
        fun at(p:Point,z:Long)=EquipmentPoint(p.x.toDouble(),p.y.toDouble(),z.toDouble())
        val bottom=fp.map{at(it,item.bottom)};val top=fp.map{at(it,item.bottom+item.height)}
        return listOf(bottom+bottom.first(),top+top.first())+fp.indices.map{listOf(bottom[it],top[it])}
    }
}

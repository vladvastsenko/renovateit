package fi.vladi.renovateit.geometry

import kotlin.math.roundToInt

enum class DrawingPaper(val widthMm:Int,val heightMm:Int){
    A4(297,210), A3(420,297);
    val widthPt:Int get()=(widthMm*72.0/25.4).roundToInt()
    val heightPt:Int get()=(heightMm*72.0/25.4).roundToInt()
}
enum class DrawingScale(val denominator:Int){ S20(20), S25(25), S50(50) }
object TechnicalPrint{
    // PDF user space is measured in points (1/72 inch); model is micrometres.
    fun pointsPerMicrometre(scale:DrawingScale)=72.0/(25400.0*scale.denominator)
    fun fits(width:Double,height:Double,paper:DrawingPaper,scale:DrawingScale):Boolean{
        require(width.isFinite()&&height.isFinite()&&width>0&&height>0)
        val factor=pointsPerMicrometre(scale)
        return width*factor<=paper.widthPt-112 && height*factor<=paper.heightPt-176
    }
    // Full-page elevation reserves 24pt side margins, 80pt header, 45pt
    // footer, plus 150pt horizontal / 130pt vertical annotation clearance.
    fun elevationFits(width:Double,height:Double,paper:DrawingPaper,scale:DrawingScale):Boolean{
        require(width.isFinite()&&height.isFinite()&&width>0&&height>0)
        val factor=pointsPerMicrometre(scale)
        return width*factor<=paper.widthPt-198 && height*factor<=paper.heightPt-255
    }
    fun elevationsFit(plans:List<RoomPlan>,paper:DrawingPaper,scale:DrawingScale):Boolean =
        plans.isNotEmpty()&&plans.all{p->p.vertices.indices.all{i->
            elevationFits(RoomGeometry.edgeLength(p,i),p.wallHeight.toDouble(),paper,scale)
        }}
    fun bounds(rooms:List<PositionedRoom>):Pair<Double,Double>{
        require(rooms.isNotEmpty())
        return (rooms.maxOf{it.position.left+it.width}-rooms.minOf{it.position.left}).toDouble() to
            (rooms.maxOf{it.position.top+it.height}-rooms.minOf{it.position.top}).toDouble()
    }
}

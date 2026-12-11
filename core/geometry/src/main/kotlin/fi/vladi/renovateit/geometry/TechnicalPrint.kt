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
    fun bounds(rooms:List<PositionedRoom>):Pair<Double,Double>{
        require(rooms.isNotEmpty())
        return (rooms.maxOf{it.position.left+it.width}-rooms.minOf{it.position.left}).toDouble() to
            (rooms.maxOf{it.position.top+it.height}-rooms.minOf{it.position.top}).toDouble()
    }
}

package fi.vladi.renovateit.geometry

import kotlin.math.*

/** Exact herringbone lattice for unequal rectangular pitches.
 * Horizontal L x W at (0,0) and vertical W x L at (L,0) repeat
 * by (W,-W) and (L,L). Fundamental area is 2*L*W.
 * Real tile rectangles leave the specified joint at right and bottom. */
object HerringboneGrid {
    fun visit(minX:Double,minY:Double,maxX:Double,maxY:Double,
              originX:Double,originY:Double,longPitch:Long,shortPitch:Long,
              cell:(x:Double,y:Double,vertical:Boolean,row:Long)->Unit){
        require(longPitch>shortPitch && shortPitch>0){"Herringbone requires unequal rectangular sides"}
        val l=longPitch.toDouble();val w=shortPitch.toDouble()
        val loX=minX-originX;val hiX=maxX-originX
        val loY=minY-originY;val hiY=maxY-originY
        val m0=floor((loX+loY-2*l-w)/(2*l)).toLong()
        val m1=ceil((hiX+hiY)/(2*l)).toLong()
        require(m1-m0+1 in 1..100000){"Herringbone exceeds cell limit"}
        var count=0L
        for(m in m0..m1){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            for(vertical in listOf(false,true)){
                val bx=m*l+(if(vertical)l else 0.0)
                val by=m*l
                val dx=if(vertical)w else l
                val dy=if(vertical)l else w
                val k0=floor(max((loX-bx-dx)/w,(by-hiY)/w)).toLong()
                val k1=ceil(min((hiX-bx)/w,(by+dy-loY)/w)).toLong()
                if(k1<k0)continue
                count+=k1-k0+1
                require(count<=100000){"Herringbone exceeds cell limit"}
                for(k in k0..k1){
                    if(Thread.currentThread().isInterrupted)throw InterruptedException()
                    val x=bx+k*w;val y=by-k*w
                    if(x<hiX && x+dx>loX && y<hiY && y+dy>loY)
                        cell(originX+x,originY+y,vertical,-k)
                }
            }
        }
    }
}

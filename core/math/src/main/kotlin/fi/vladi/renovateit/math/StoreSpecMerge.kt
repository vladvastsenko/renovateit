package fi.vladi.renovateit.math

/** Combine explicit facts belonging to one selected page. Conflicts are left
 * empty for the user to resolve; this does not authenticate a product. */
object StoreSpecMerge{
    fun combine(a:CatalogMaterial,b:CatalogMaterial):CatalogMaterial{
        require(a.kind==b.kind&&a.sourceUrl==b.sourceUrl&&a.sourceUrl.isNotBlank())
        if(a.barcode.isNotBlank()&&b.barcode.isNotBlank()&&!StoreDraft.sameVerifiedCode(a.barcode,b.barcode))throw ProductBarcodeMismatch()
        fun field(x:String,y:String):String=when{
            x.isBlank()->y
            y.isBlank()->x
            x.toBigDecimalOrNull()?.let{v->y.toBigDecimalOrNull()?.compareTo(v)==0}==true->x
            x==y->x
            else->""
        }
        val w=field(a.width,b.width);val l=field(a.length,b.length)
        val pack=if((a.width.isNotBlank()&&b.width.isNotBlank()&&w.isBlank())||(a.length.isNotBlank()&&b.length.isNotBlank()&&l.isBlank()))""else field(a.pack,b.pack)
        val repeat=field(a.repeat,b.repeat)
        val offset=field(a.offset,b.offset).takeUnless{v->v.isNotBlank()&&repeat.isNotBlank()&&v.toBigDecimal().signum()>0&&v.toBigDecimal()>=repeat.toBigDecimal()}.orEmpty()
        return a.copy(width=w,length=l,pack=pack,repeat=repeat,offset=offset,
            photo=a.photo.ifBlank{b.photo})
    }
}

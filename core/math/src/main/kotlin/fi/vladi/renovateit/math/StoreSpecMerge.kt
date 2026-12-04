package fi.vladi.renovateit.math

/** Combine explicit facts belonging to one selected page. Conflicts are left
 * empty for the user to resolve; this does not authenticate a product. */
object StoreSpecMerge{
    fun combine(a:CatalogMaterial,b:CatalogMaterial):CatalogMaterial=combineAll(listOf(a,b))

    /** Merge all sources once, so a third source cannot fill an earlier conflict. */
    fun combineAll(cards:List<CatalogMaterial>,blocked:Set<String> = emptySet()):CatalogMaterial{
        val a=cards.first()
        require(a.sourceUrl.isNotBlank()&&cards.all{it.kind==a.kind&&it.sourceUrl==a.sourceUrl})
        val codes=cards.map{it.barcode}.filter{it.isNotBlank()}
        if(codes.isNotEmpty()&&codes.any{!StoreDraft.sameVerifiedCode(codes.first(),it)&&codes.first()!=it})throw ProductBarcodeMismatch()
        fun values(get:(CatalogMaterial)->String)=cards.map(get).filter{it.isNotBlank()}.distinctBy{it.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString()?:it}
        fun field(key:String,get:(CatalogMaterial)->String)=if(key in blocked)""else values(get).singleOrNull().orEmpty()
        val w=field("width"){it.width};val l=field("length"){it.length}
        val dimensionsConflict="width" in blocked||"length" in blocked||values{it.width}.size>1||values{it.length}.size>1
        val pack=if(dimensionsConflict)""else field("pack"){it.pack}
        val repeat=field("repeat"){it.repeat}.takeUnless{v->v.isNotBlank()&&l.isNotBlank()&&v.toBigDecimal()>l.toBigDecimal()}.orEmpty()
        val offset=field("offset"){it.offset}.takeUnless{v->v.isNotBlank()&&repeat.isNotBlank()&&v.toBigDecimal().signum()>0&&v.toBigDecimal()>=repeat.toBigDecimal()}.orEmpty()
        return a.copy(width=w,length=l,pack=pack,repeat=repeat,offset=offset,
            packAreaM2=field("packAreaM2"){it.packAreaM2},
            thicknessMm=field("thicknessMm"){it.thicknessMm},
            photo=cards.firstOrNull{it.photo.isNotBlank()}?.photo.orEmpty())
    }
}

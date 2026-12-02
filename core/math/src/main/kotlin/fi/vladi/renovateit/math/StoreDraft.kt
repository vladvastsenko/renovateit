package fi.vladi.renovateit.math

/** Conservative identity and package matching for OCR suggestions. */
object StoreDraft{
    fun sameVerifiedCode(a:String,b:String):Boolean{
        val code=MaterialLabelParser.gtin(a)?:return false
        return code==MaterialLabelParser.gtin(b)
    }
    fun compatibleLabel(card:CatalogMaterial,facts:LabelFacts):Boolean{
        fun equalOrUnknown(a:String,b:String)=a.isBlank()||b.isBlank()||
            a.toBigDecimalOrNull()?.let{v->b.toBigDecimalOrNull()?.compareTo(v)==0}==true
        if(!equalOrUnknown(card.volume,facts.volume)||!equalOrUnknown(card.pack,facts.pack))return false
        if(card.wetUnit.isNotBlank()&&facts.wetUnit.isNotBlank()&&card.wetUnit!=facts.wetUnit)return false
        if(!equalOrUnknown(card.width,facts.width)||!equalOrUnknown(card.length,facts.length))return false
        return true
    }
}

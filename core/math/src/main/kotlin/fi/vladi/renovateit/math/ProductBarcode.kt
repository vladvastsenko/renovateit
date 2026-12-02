package fi.vladi.renovateit.math

/** A list of alternative GTINs is not a single product identifier.
 * A scanned GTIN must be explicitly present in the product evidence. */
class ProductBarcodeMismatch:IllegalArgumentException("GTIN not confirmed by source")

object ProductBarcode{
    fun resolve(values:List<String>,expected:String=""):String{
        val codes=values.flatMap{it.split(Regex("""[,;\s]+"""))}.filter{MaterialLabelParser.gtin(it)!=null}
            .distinctBy{MaterialLabelParser.gtin(it)}
        if(expected.isNotBlank()){
            if(MaterialLabelParser.gtin(expected)==null)throw ProductBarcodeMismatch()
            if(codes.none{MaterialLabelParser.sameCode(it,expected)})throw ProductBarcodeMismatch()
            return expected
        }
        return codes.singleOrNull().orEmpty()
    }
    fun verify(expected:String,actual:String){
        if(expected.isNotBlank())resolve(listOf(actual),expected)
    }
}

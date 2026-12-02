package fi.vladi.renovateit.math

/** A list of alternative GTINs is not a single product identifier.
 * A scanned GTIN must be explicitly present in the product evidence. */
object ProductBarcode{
    fun resolve(values:List<String>,expected:String=""):String{
        val codes=values.flatMap{it.split(Regex("""[,;\s]+"""))}.filter{MaterialLabelParser.gtin(it)!=null}
            .distinctBy{MaterialLabelParser.gtin(it)}
        if(expected.isNotBlank()){
            require(MaterialLabelParser.gtin(expected)!=null){"Invalid scanned GTIN"}
            require(codes.any{MaterialLabelParser.sameCode(it,expected)}){"GTIN not confirmed by source"}
            return expected
        }
        return codes.singleOrNull().orEmpty()
    }
    fun verify(expected:String,actual:String){
        if(expected.isNotBlank())resolve(listOf(actual),expected)
    }
}

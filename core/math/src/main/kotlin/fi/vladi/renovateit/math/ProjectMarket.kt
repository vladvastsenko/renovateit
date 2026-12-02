package fi.vladi.renovateit.math

/** ISO currency is explicit, never inferred from interface language or exchange rates. */
data class ProjectMarket(val country:String="",val currency:String="EUR"){
    init {
        require(country.isEmpty()||country in EuropeanRetailers.countries)
        require(currency in currencies)
    }
    companion object{
        val currencies=listOf("EUR","GBP","SEK","NOK","DKK","PLN","CZK","CHF","HUF","RON","BGN","ISK","RSD","ALL","BAM","MKD","MDL","UAH","TRY","GEL","RUB","BYN","USD")
    }
    fun priceFrom(amount:String,sourceCurrency:String):String=if(currency==sourceCurrency)amount else "0"
}

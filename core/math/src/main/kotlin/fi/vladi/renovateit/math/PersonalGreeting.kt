package fi.vladi.renovateit.math

enum class GreetingPeriod { NIGHT, MORNING, DAY, EVENING }
object PersonalGreeting{
    const val MAX_NAME_LENGTH=40
    fun cleanName(value:String):String{
        val name=value.trim()
        require(name.length<=MAX_NAME_LENGTH && name.none{it.isISOControl()||it=='\u2028'||it=='\u2029'})
        return name
    }
    fun period(hour:Int):GreetingPeriod{
        require(hour in 0..23)
        return when(hour){in 0..4->GreetingPeriod.NIGHT;in 5..11->GreetingPeriod.MORNING;in 12..17->GreetingPeriod.DAY;else->GreetingPeriod.EVENING}
    }
}

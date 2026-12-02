package fi.vladi.renovateit.math
import org.junit.Test
import org.junit.Assert.*
class PersonalGreetingTest{
    @Test fun allHours(){
        assertEquals(List(5){GreetingPeriod.NIGHT}+List(7){GreetingPeriod.MORNING}+List(6){GreetingPeriod.DAY}+List(6){GreetingPeriod.EVENING},(0..23).map(PersonalGreeting::period))
    }
    @Test fun optionalName(){
        assertEquals("Алекс",PersonalGreeting.cleanName("  Алекс  "))
        assertEquals("",PersonalGreeting.cleanName("  "))
        assertEquals("Anne-Marie",PersonalGreeting.cleanName("Anne-Marie"))
        assertTrue(runCatching{PersonalGreeting.cleanName("A\nB")}.isFailure)
        assertTrue(runCatching{PersonalGreeting.cleanName("x".repeat(41))}.isFailure)
    }
}

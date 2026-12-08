package com.videograb.android;
import org.junit.Test;import static org.junit.Assert.*;
public class ScheduleRulesTest{
 @Test public void dueAndFuture(){assertEquals(0,ScheduleRules.time(1000,0));assertEquals(901000,ScheduleRules.time(1000,15));assertFalse(ScheduleRules.due("scheduled",901000,900999));assertTrue(ScheduleRules.due("scheduled",901000,901000));assertFalse(ScheduleRules.due("paused",901000,999999));}
 @Test public void languageOptions(){assertEquals("ar.*,en.*",ScheduleRules.subtitleLanguage(3));assertEquals("",ScheduleRules.safeLanguage("all"));assertEquals("ar.*",ScheduleRules.safeLanguage("ar.*"));}
}
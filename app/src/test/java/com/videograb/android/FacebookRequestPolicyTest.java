package com.videograb.android;
import org.junit.Test;import static org.junit.Assert.*;
public class FacebookRequestPolicyTest {
 @Test public void enablesOnlyForFacebookWhenRuntimeSupportExists(){
  assertTrue(FacebookRequestPolicy.shouldImpersonate("https://www.facebook.com/share/r/abc/",true));
  assertTrue(FacebookRequestPolicy.shouldImpersonate("https://fb.watch/abc/",true));
  assertFalse(FacebookRequestPolicy.shouldImpersonate("https://www.youtube.com/watch?v=abc",true));
  assertFalse(FacebookRequestPolicy.shouldImpersonate("https://www.facebook.com/reel/abc",false));
 }
}
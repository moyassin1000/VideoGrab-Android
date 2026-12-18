package com.videograb.android;
import org.junit.Test;import static org.junit.Assert.*;
public class AccessIssueTest {
 @Test public void facebookAge(){assertEquals(AccessIssue.Kind.AGE,AccessIssue.classify("ERROR: [facebook] 2918560885182095: This video is age-restricted and requires authentication."));}
 @Test public void categories(){assertEquals(AccessIssue.Kind.LOGIN,AccessIssue.classify("Login required"));assertEquals(AccessIssue.Kind.PRIVATE,AccessIssue.classify("Private video"));assertEquals(AccessIssue.Kind.RATE,AccessIssue.classify("HTTP Error 429"));assertEquals(AccessIssue.Kind.NETWORK,AccessIssue.classify("connection reset"));assertEquals(AccessIssue.Kind.REMOVED,AccessIssue.classify("Video has been removed"));assertEquals(AccessIssue.Kind.EXTRACTOR,AccessIssue.classify("Unable to extract data"));}
 @Test public void specificFailures(){
  assertEquals(AccessIssue.Kind.FORBIDDEN,AccessIssue.classify("ERROR: HTTP Error 403: Forbidden"));
  assertEquals(AccessIssue.Kind.NETWORK,AccessIssue.classify("HTTP Error 503"));
  assertEquals(AccessIssue.Kind.DRM,AccessIssue.classify("DRM protected video"));
  assertEquals(AccessIssue.Kind.NO_FORMAT,AccessIssue.classify("Requested format is not available"));
  assertEquals(AccessIssue.Kind.LIVE,AccessIssue.classify("Live streams are not supported"));
  assertEquals(AccessIssue.Kind.PLAYLIST,AccessIssue.classify("Choose one video, not a playlist"));
  assertEquals(AccessIssue.Kind.ENGINE,AccessIssue.classify("Video engine initialization failed: IOException"));
 }
 @Test public void restricted(){assertTrue(AccessIssue.restricted(AccessIssue.Kind.AGE));assertFalse(AccessIssue.restricted(AccessIssue.Kind.NETWORK));}
}
package com.videograb.android;
import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
public class BatchLinksTest {
 @Test public void uniqueAndHttpsOnly(){assertEquals(Arrays.asList("https://example.com/a","https://example.com/b"),BatchLinks.parse("https://example.com/a\nhttps://example.com/a http://example.com/c https://example.com/b"));}
 @Test public void limits(){assertEquals(1,BatchLinks.concurrency(-1));assertEquals(3,BatchLinks.concurrency(9));assertEquals(8192,BatchLinks.rate(9000));StringBuilder s=new StringBuilder();for(int i=0;i<30;i++)s.append("https://example.com/").append(i).append(" ");assertEquals(20,BatchLinks.parse(s.toString()).size());}
}
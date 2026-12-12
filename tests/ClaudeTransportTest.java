package com.shwan.quotaglass;
import java.io.*;
import java.net.*;

public final class ClaudeTransportTest {
 static int code=200,size=2;static Fake last;
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static final class Fake extends HttpURLConnection {
  Fake(URL url){super(url);}public void disconnect(){}public boolean usingProxy(){return false;}public void connect(){}
  @Override public int getResponseCode(){return code;}
  @Override public InputStream getInputStream(){return new ByteArrayInputStream(new byte[size]);}
 }
 public static void main(String[] a)throws Exception{
  URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){last=new Fake(u);return last;}}:null);
  boolean rejected=false;try{ClaudeWebTransport.organizations("sessionKey=ok\r\nX:bad");}catch(IllegalArgumentException e){rejected=true;}check(rejected,"reject header injection");
  ClaudeWebTransport.organizations("sessionKey=abc");check("claude.ai".equals(last.getURL().getHost()),"fixed HTTPS host");
  check(!last.getInstanceFollowRedirects(),"no redirects");check("sessionKey=abc".equals(last.getRequestProperty("Cookie")),"only supplied session cookie");
  rejected=false;try{ClaudeWebTransport.usage("../evil","sessionKey=abc");}catch(IllegalArgumentException e){rejected=true;}check(rejected,"reject path injection");
  code=302;boolean redirect=false;try{ClaudeWebTransport.organizations("sessionKey=abc");}catch(ClaudeWebTransport.HttpStatus e){redirect=e.code==302;}check(redirect,"redirect returned as error");
  code=200;size=262145;boolean tooBig=false;try{ClaudeWebTransport.organizations("sessionKey=abc");}catch(IllegalArgumentException e){tooBig=true;}check(tooBig,"bounded response");
  System.out.println("PASS Claude web transport security and bounds");
 }
}

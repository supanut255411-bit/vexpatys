package org.slf4j; public final class LoggerFactory { public static Logger getLogger(String n){ return new Logger(){
 public void info(String s){System.out.println("[log] "+s);} public void info(String s,Object a){System.out.println("[log] "+s+" "+a);}
 public void info(String s,Object a,Object b){System.out.println("[log] "+s+" "+a+" "+b);} public void info(String s,Object... a){System.out.println("[log] "+s+" "+java.util.Arrays.toString(a));}
 public void warn(String s,Object a){System.out.println("[warn] "+s+" "+a);} public void warn(String s,Object a,Object b){System.out.println("[warn] "+s+" "+a+" "+b);}
 public void error(String s,Object... a){System.out.println("[ERROR] "+s+" "+java.util.Arrays.toString(a));} }; } }

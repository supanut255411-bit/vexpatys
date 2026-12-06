package org.slf4j; public interface Logger { void info(String s); void info(String s,Object a); void info(String s,Object a,Object b); void info(String s,Object... a);
 void warn(String s,Object a); void warn(String s,Object a,Object b); void error(String s,Object... a); }

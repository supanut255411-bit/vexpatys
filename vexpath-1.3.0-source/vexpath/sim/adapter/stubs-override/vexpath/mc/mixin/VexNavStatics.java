package vexpath.mc.mixin; import java.util.List;
public interface VexNavStatics { List<Object> TEST_FIELDS = new java.util.concurrent.CopyOnWriteArrayList<>(); static List<?> vexpath$fields(){ return TEST_FIELDS; } }

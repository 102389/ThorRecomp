package org.thorrecomp.gba;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Bounded, allowlisted decoder for Android's native tombstone wire format.
 * Schema reference: AOSP system/core debuggerd/proto/tombstone.proto.
 * Never persists memory, absolute addresses, raw paths, logcat or open FDs. */
final class DiagnosticTrace {
    static final int MAX_TRACE=4*1024*1024;
    static final int MAX_FRAMES=64;
    private static final Pattern ANR_FRAME=Pattern.compile("^\\s*at ([A-Za-z0-9_.$<>]+)\\(([A-Za-z0-9_.$:-]{1,160}|Native method|Unknown Source)\\)\\s*$");
    static String clean(String value,int max) {
        if(value==null)return "";
        String s=value.substring(0,Math.min(max,value.length()));
        return s.replaceAll("(?:[A-Za-z]:)?[/\\\\][^\\s:;]*[/\\\\](chunk[0-9]{4,}\\.c)(?=[:\\s]|$)","$1").replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","?").replaceAll("(?i)(?:https?://|content://)\\S+","[uri]")
            .replaceAll("(?:[A-Za-z]:)?[/\\\\][^\\s:;]+","[path]");
    }
    static String module(String value) {
        int i=Math.max(value.lastIndexOf('/'),value.lastIndexOf('!'));
        String name=value.substring(i+1);
        return name.matches("[A-Za-z0-9_.+-]{1,128}")?name:"[anonymous]";
    }
    static String symbol(String value) {
        return value.matches("[A-Za-z0-9_.$:<>~(),* &+\\[\\]-]{1,512}")?value:"[unavailable]";
    }
    static String nativeTrace(InputStream input) throws IOException {
        byte[] data=input.readNBytes(MAX_TRACE+1);
        if(data.length>MAX_TRACE)throw new IOException("Native trace exceeds limit");
        Wire root=new Wire(data,0,data.length);
        long tid=-1; String panic=""; List<ThreadFrames> threads=new ArrayList<>();
        while(root.more()) {
            int tag=root.tag();
            if(tag==48)tid=root.var();
            else if(tag==114) {
                String candidate=root.string();
                if(candidate.matches("ThorRecomp Rust panic at [A-Za-z0-9_.-]+:[0-9]+:[0-9]+"))panic=candidate;
            }
            else if(tag==130) {
                Wire entry=root.sub(); long key=-1; List<String> frames=new ArrayList<>();
                while(entry.more()) {
                    int et=entry.tag();
                    if(et==8)key=entry.var();
                    else if(et==18)frames=thread(entry.sub());
                    else entry.skip(et);
                }
                if(threads.size()<256)threads.add(new ThreadFrames(key,frames));
            } else root.skip(tag);
        }
        StringBuilder out=new StringBuilder("Native tombstone (relative PCs; crashing thread "+tid+")\n");
        if(!panic.isEmpty())out.append(panic).append('\n');
        for(ThreadFrames th:threads)if(th.id==tid && tid>=0) {
            int n=0; for(String frame:th.frames)out.append(String.format(Locale.ROOT,"#%02d %s%n",n++,frame));
            if(n==0)out.append("No native frames available\n");
            return out.toString();
        }
        return out.append("Crashing thread unavailable\n").toString();
    }
    private static final class ThreadFrames {
        final long id; final List<String> frames;
        ThreadFrames(long id,List<String> frames){this.id=id;this.frames=frames;}
    }
    private static List<String> thread(Wire w)throws IOException {
        List<String> result=new ArrayList<>();
        while(w.more()) {
            int tag=w.tag();
            if(tag==34) {
                Wire f=w.sub();
                if(result.size()<MAX_FRAMES)result.add(frame(f));
            } else w.skip(tag);
        }
        return result;
    }
    private static String frame(Wire w)throws IOException {
        long pc=0,offset=0; String name="",file="",id="";
        while(w.more()) {
            int t=w.tag();
            switch(t) {
                case 8: pc=w.var();break;
                case 34: name=w.string();break;
                case 40: offset=w.var();break;
                case 50: file=w.string();break;
                case 66: id=w.string();break;
                default:w.skip(t);
            }
        }
        return "pc "+Long.toUnsignedString(pc,16)+" "+module(file)+" ("+symbol(name)+"+"+Long.toUnsignedString(offset)+")"
            +(id.matches("[0-9a-fA-F]{8,128}")?" (BuildId: "+id.toLowerCase(Locale.ROOT)+")":"");
    }
    static String anrTrace(InputStream input)throws IOException {
        byte[] content=input.readNBytes(MAX_TRACE+1);
        if(content.length>MAX_TRACE)throw new IOException("ANR trace exceeds limit");
        StringBuilder out=new StringBuilder("ANR main-thread Java frames (allowlisted)\n");
        boolean main=false;int count=0;
        for(String line:new String(content,StandardCharsets.UTF_8).split("\\r?\\n")) {
            if(line.startsWith("\"")) { if(main)break; main=line.startsWith("\"main\""); }
            if(!main)continue;
            Matcher m=ANR_FRAME.matcher(line);
            if(m.matches()) {out.append("  at ").append(m.group(1)).append('(').append(m.group(2)).append(")\n");if(++count==MAX_FRAMES)break;}
        }
        if(count==0)out.append("Main-thread frames unavailable\n");
        return out.toString();
    }
    private static final class Wire {
        final byte[] b; int p; final int end;
        Wire(byte[] b,int p,int end){this.b=b;this.p=p;this.end=end;}
        boolean more(){return p<end;}
        long var()throws IOException {
            long v=0;
            for(int i=0;i<10;i++) {
                if(!more())throw new EOFException();
                int x=b[p++]&255;
                if(i==9 && (x&254)!=0)throw new IOException("Invalid varint");
                v|=(long)(x&127)<<(i*7);
                if((x&128)==0)return v;
            }
            throw new IOException("Invalid varint");
        }
        int tag()throws IOException {
            long t=var(); if(t<=0||t>Integer.MAX_VALUE||(t>>>3)==0)throw new IOException("Invalid field");
            return (int)t;
        }
        void advance(long n)throws IOException {
            if(n<0||n>end-p)throw new EOFException();p+=(int)n;
        }
        Wire sub()throws IOException {
            long n=var(); int start=p;advance(n);return new Wire(b,start,p);
        }
        String string()throws IOException {
            Wire s=sub(); if(s.end-s.p>2048)return "";
            return new String(b,s.p,s.end-s.p,StandardCharsets.UTF_8);
        }
        void skip(int t)throws IOException {
            switch(t&7){case 0:var();break;case 1:advance(8);break;case 2:advance(var());break;case 5:advance(4);break;default:throw new IOException("Unsupported wire type");}
        }
    }
}

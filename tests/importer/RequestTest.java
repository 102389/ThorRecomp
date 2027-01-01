package org.thorrecomp.gba;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.zip.*;

public final class RequestTest {
    public static void main(String[] args) throws Exception {
        byte[] data=Files.readAllBytes(Path.of(args[0]));
        HomebrewRequest.validate(data);
        try {
            HomebrewRequest.validate(new byte[3]); throw new AssertionError("accepted unaligned");
        } catch(IOException expected) {}
        try {
            HomebrewRequest.readBounded(new ByteArrayInputStream(new byte[262145]),262144);
            throw new AssertionError("accepted oversize");
        } catch(IOException expected) {}
        if(!HomebrewRequest.hash("abc".getBytes()).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")) throw new AssertionError("SHA");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        HomebrewRequest.export(data,out);
        Files.write(Path.of(args[1]),out.toByteArray());
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            if(!z.getNextEntry().getName().equals("request.json")) throw new AssertionError("manifest");
            z.readAllBytes(); z.closeEntry();
            if(!z.getNextEntry().getName().equals("program.bin") || !Arrays.equals(data,z.readAllBytes())) throw new AssertionError("payload");
            if(z.getNextEntry()!=null) throw new AssertionError("extra file");
        }
        System.out.println("PASS: limits, SHA-256, request format, payload");
    }
}

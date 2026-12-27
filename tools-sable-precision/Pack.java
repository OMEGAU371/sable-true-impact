import java.io.*;
import java.util.zip.*;
import java.nio.file.*;
import net.jpountz.lz4.*;
class Pack {
 static boolean done;
 static byte[] patch(InputStream input, int depth, byte[] dll) throws Exception {
  var bytes=new ByteArrayOutputStream();
  try(var zin=new ZipInputStream(input);var zip=new ZipOutputStream(depth==2?new LZ4FrameOutputStream(bytes):bytes)){
    for(ZipEntry e;(e=zin.getNextEntry())!=null;){
      var name=e.getName();
      var next=new ZipEntry(name); next.setTime(e.getTime());zip.putNextEntry(next);
      if(depth==0 && name.endsWith("sable_rapier-1.21.1-2.0.7.jar"))zip.write(patch(new ByteArrayInputStream(zin.readAllBytes()),1,dll));
      else if(depth==1 && name.endsWith("sable_rapier_binaries.zip.l4z"))zip.write(patch(new LZ4FrameInputStream(new ByteArrayInputStream(zin.readAllBytes())),2,dll));
      else if(depth==2 && name.equals("sable_rapier_x86_64_windows.dll")){zip.write(dll);done=true;}
      else zin.transferTo(zip);
      zip.closeEntry();
    }
    if(depth==0){zip.putNextEntry(new ZipEntry("META-INF/local-frame.txt"));zip.write(("Modified Windows x64 native library for local testing. Sable by RyanHCode, based on wefcdse/sable-floating-origin 4b873af and wefcdse/rapier 93cab0d. Modified frame selection and kinematic coordinates. https://polyformproject.org/licenses/shield/1.0.0/").getBytes());zip.closeEntry();}
  }
  return bytes.toByteArray();
 }
 public static void main(String[] a)throws Exception{
  var out=patch(Files.newInputStream(Path.of(a[0])),0,Files.readAllBytes(Path.of(a[1])));
  if(!done)throw new IOException("DLL entry missing");
  Files.write(Path.of(a[2]),out);
 }
}

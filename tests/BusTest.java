package nl.robot.d435shot;
import java.util.Arrays;

public final class BusTest {
  public static void main(String[] args) {
    byte[] req = Bus.read(1,56,2);
    assert Arrays.equals(req,new byte[]{-1,-1,1,4,2,56,2,(byte)190});
    byte[] sync = Bus.syncPosition();
    assert sync.length==11 && Bus.u(sync,4)==130;
    int sum=0;
    for(int i=2;i<sync.length;i++) sum+=Bus.u(sync,i);
    assert (sum&255)==255;
    byte[] reply = {-1,-1,1,4,0,11,0,(byte)239};
    assert Bus.word(Bus.response(reply,8,1,2),1)==11;
    assert Bus.response(reply,7,1,2)==null;
    assert Bus.response(reply,8,2,2)==null;
    reply[6]=1;
    assert Bus.response(reply,8,1,2)==null;
    byte[] bundle={7,-1,-1,1,4,0,11,0,(byte)239,-1,-1,2,4,0,(byte)251,15,(byte)239};
    assert Bus.word(Bus.response(bundle,bundle.length,2,2),1)==4091;
    for(int id:new int[]{-1,254,255}){
      try {Bus.read(id,56,2);throw new AssertionError("Invalid address accepted");}
      catch(IllegalArgumentException expected){}
    }
    System.out.println("Packet checks passed");
  }
}

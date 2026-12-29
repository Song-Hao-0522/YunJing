import com.zcshou.service.RunPath;
public class SpeedTest {
 public static void main(String[] args) {
  double k=Math.toDegrees(1/6371008.8);
  RunPath p=new RunPath(new double[]{0,0,k*100,0,k*100,k*200},3,0);
  double[] f=new double[3];
  p.sample(5000,f);
  p.setSpeed(10,5000);
  p.sample(5000,f);
  if(Math.abs(p.travelled-15)>0.001)throw new AssertionError();
  p.sample(14000,f);
  if(Math.abs(p.travelled-105)>0.001||p.segment<1)throw new AssertionError();
  p.setSpeed(1.2,14000);
  p.setSpeed(3.6,14000);
  p.sample(24000,f);
  if(Math.abs(p.travelled-141)>0.001)throw new AssertionError();
  if(!p.sample(69000,f)||Math.abs(p.travelled-300)>0.001)throw new AssertionError();
  System.out.println("PASS speed transition, corner, paused speed change, arrival");
 }
}

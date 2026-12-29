import com.zcshou.utils.MapUtils;
import com.zcshou.service.RunPath;
import java.io.*;
import java.util.*;
class OrderCheck {
 public static void main(String[] args)throws Exception{
  BufferedReader in=new BufferedReader(new InputStreamReader(System.in));
  double[] src=RunPath.decode(in.readLine().trim());
  int n=(src.length-1)/2;
  double[][] target=new double[n][];
  for(int i=0;i<n;i++)target[i]=MapUtils.bd2wgs(src[1+2*i],src[2+2*i]);
  List<double[]> samples=new ArrayList<>();
  String line;while((line=in.readLine())!=null){
    if(line.isBlank())continue;
    String[] pair=line.trim().split(",");
    samples.add(new double[]{Double.parseDouble(pair[0]), Double.parseDouble(pair[1])});
  }
  System.out.println("nodes="+n+" samples="+samples.size()+" speed="+src[0]);
  int last=-1;
  for(int i=0;i<n;i++){
    double best=1e9;int idx=-1;
    for(int j=0;j<samples.size();j++){
      double[] sample=samples.get(j);
      double gap=111195*Math.hypot((sample[0]-target[i][0])*Math.cos(Math.toRadians(target[i][1])),sample[1]-target[i][1]);
      if(gap<best){best=gap;idx=j;}
    }
    System.out.printf(Locale.ROOT,"node %d: nearest GPS sample %d, gap %.2f m%n",i+1,idx,best);
    if(idx<=last||best>Math.max(2.0,src[0]*0.65))throw new AssertionError("order or distance");
    last=idx;
  }
  System.out.println("PASS: system GPS samples followed the chosen route in order");
 }
}

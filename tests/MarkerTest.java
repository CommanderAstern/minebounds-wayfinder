package wayfinder;
public class MarkerTest {
 static void check(boolean result){if(!result)throw new AssertionError();}
 public static void main(String[] args){
  var s=Marker.project(0,0,2,800,450);
  check(s.x()==400&&s.y()==225&&!s.edge());
  s=Marker.project(1,1,2,800,450);
  check(s.x()==600&&s.y()==113);
  check(Marker.project(0,0,-1,800,450).x()==786);
  check(Marker.project(-1,0,0,800,450).x()==14);
  check(Marker.project(0,-3,1,800,450).y()==423);
  check(Marker.project(Double.NaN,0,1,800,450)==null);
  for(int i=-8;i<=8;i++)for(int j=-8;j<=8;j++)for(int k=-8;k<=8;k++){
    s=Marker.project(i,j,k,427,239);
    check(s.x()>=14&&s.x()<=413&&s.y()>=27&&s.y()<=212);
    if(k<=0)check(s.edge()&&s.behind());
  }
  System.out.println("Marker projection passed, 4913 directions and depths");
 }
}

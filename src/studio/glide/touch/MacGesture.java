package studio.glide.touch;

/** Distances are in dp. Positive Y points down. Codes are USB HID keyboard usages. */
final class MacGesture {
 static final int RIGHT=79,LEFT=80,UP=82,F11=68;
 // Keep the contact IDs on release. Omitting ID 2 leaves a finger down on ColorOS.
 static byte[] data(int n,int x,int y,int b){
  int x1=x-(n==2?345:0),x2=x+345;
  return new byte[]{(byte)(n==0?1:3),1,(byte)x1,(byte)(x1>>8),(byte)y,(byte)(y>>8),
   (byte)(n==2?3:1),2,(byte)x2,(byte)(x2>>8),(byte)y,(byte)(y>>8),(byte)n,(byte)b};
 }

 static int scrollAxis(float[] dx,float[] dy){
  float x=(dx[0]+dx[1])/2,y=(dy[0]+dy[1])/2;
  if(dx[0]*dx[1]+dy[0]*dy[1]<=0||Math.hypot(x,y)<5)return 0;
  return Math.abs(x)>Math.abs(y)?1:2;
 }
 static boolean drag(float[] dx,float[] dy){
  float x=(dx[0]+dx[1]+dx[2])/3,y=(dy[0]+dy[1]+dy[2])/3;
  if(Math.hypot(x,y)<6)return false;
  for(int i=0;i<3;i++)if(dx[i]*x+dy[i]*y<=0)return false;
  return true;
 }

 static int shortcut(int n,float[] startX,float[] startY,float[] dx,float[] dy){
  if(n!=4)return 0;
  float x=0,y=0,cx=0,cy=0;
  for(int i=0;i<n;i++){
   x+=dx[i]/n;y+=dy[i]/n;cx+=startX[i]/n;cy+=startY[i]/n;
  }
  if(Math.hypot(x,y)<22){
   float spread=0;
   for(int i=0;i<n;i++){
    float u=startX[i]-cx,v=startY[i]-cy;
    double delta=Math.hypot(u+dx[i]-x,v+dy[i]-y)-Math.hypot(u,v);
    if(delta<8)return 0;
    spread+=delta;
   }
   return spread>4*22?F11:0;
  }
  boolean horizontal=Math.abs(x)>1.35f*Math.abs(y);
  if(!horizontal&&(y>=0||Math.abs(y)<=1.35f*Math.abs(x)))return 0;
  float travel=horizontal?x:y;
  if(Math.abs(travel)<36)return 0;
  for(int i=0;i<n;i++)if((horizontal?dx[i]:dy[i])*Math.signum(travel)<14)return 0;
  return horizontal?(x>0?LEFT:RIGHT):UP;
 }
}

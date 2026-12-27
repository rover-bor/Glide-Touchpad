package studio.glide.touch;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.provider.Settings;
import org.xmlpull.v1.XmlPullParser;

/** Resolve the on-device pointer artwork and hotspot instead of shipping a cursor bitmap. */
final class MouseIcon {
 private Drawable icon;
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path outline=new Path();
 private float hotX,hotY;
 final float density;
 MouseIcon(Context c){
  density=c.getResources().getDisplayMetrics().density;
  boolean large=false;
  try{large=Settings.Secure.getInt(c.getContentResolver(),"accessibility_large_pointer_icon",0)==1;}
  catch(SecurityException ignored){}
  if(large)load(c,"pointer_arrow_large_icon",false);
  if(icon==null&&Build.VERSION.SDK_INT>=35)load(c,"pointer_arrow_vector_icon",true);
  if(icon==null)load(c,"pointer_arrow_icon",false);
  outline.moveTo(0,0);outline.lineTo(0,17);outline.lineTo(6,11);outline.lineTo(15,10);outline.close();
  paint.setStrokeJoin(Paint.Join.ROUND);
 }
 void load(Context c,String name,boolean vector){
  Resources r=c.getResources();
  int xml=r.getIdentifier(name,"drawable","android");
  if(xml==0)return;
  try(XmlResourceParser parser=r.getXml(xml)){
   while(parser.next()!=XmlPullParser.START_TAG&&parser.getEventType()!=XmlPullParser.END_DOCUMENT){}
   if(!"pointer-icon".equals(parser.getName()))return;
   int bitmap=parser.getAttributeResourceValue("http://schemas.android.com/apk/res/android","bitmap",0);
   if(bitmap==0)return;
   Resources.Theme theme=r.newTheme();
   if(vector){
    int fill=r.getIdentifier("PointerIconVectorStyleFillBlack","style","android");
    int stroke=r.getIdentifier("PointerIconVectorStyleStrokeWhite","style","android");
    if(fill==0||stroke==0)return;
    theme.applyStyle(fill,true);theme.applyStyle(stroke,true);
   }
   int[] attrs={android.R.attr.hotSpotX,android.R.attr.hotSpotY};
   TypedArray values=theme.obtainStyledAttributes(parser,attrs,0,0);
   try{hotX=values.getDimension(0,density*4.5f);hotY=values.getDimension(1,density*3.5f);}
   finally{values.recycle();}
   Drawable loaded=r.getDrawable(bitmap,theme).mutate();
   if(loaded.getIntrinsicWidth()<=0||loaded.getIntrinsicHeight()<=0)return;
   loaded.setBounds(0,0,loaded.getIntrinsicWidth(),loaded.getIntrinsicHeight());
   icon=loaded;
   android.util.Log.i("GlideCursor",name+" "+icon.getBounds().width()+"x"+icon.getBounds().height()+" hotspot="+hotX+","+hotY);
  }catch(Exception e){android.util.Log.w("GlideCursor","No "+name,e);}
 }
 void draw(Canvas canvas,float x,float y){
  canvas.save();
  if(icon!=null){
   canvas.translate(Math.round(x-hotX),Math.round(y-hotY));icon.draw(canvas);
  }else{
   canvas.translate(x,y);canvas.scale(density,density);paint.setStrokeWidth(2);
   paint.setStyle(Paint.Style.STROKE);paint.setColor(Color.WHITE);canvas.drawPath(outline,paint);
   paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);canvas.drawPath(outline,paint);
  }
  canvas.restore();
 }
}

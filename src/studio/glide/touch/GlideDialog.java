package studio.glide.touch;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.Arrays;

/** A fixed heading and action bar around scrollable instructions or device rows. */
final class GlideDialog extends Dialog {
 final Main a;
 final LinearLayout body,items,actions;
 final TextView heading;
 TextView primaryButton,negativeButton;
 String[] shown;
 int recent=-1;
 Runnable afterDismiss;

 static void style(Main a,Dialog dialog){
  Window w=dialog.getWindow();
  w.setBackgroundDrawable(a.box(a.bg,26));
  w.setLayout(a.dp(Math.min(396,a.getResources().getConfiguration().screenWidthDp-28)),-2);
  a.wake(w);
 }
 GlideDialog(Main owner,String title){
  super(owner);a=owner;
  requestWindowFeature(Window.FEATURE_NO_TITLE);
  setCanceledOnTouchOutside(true);
  LinearLayout root=a.row(true);
  root.setPadding(a.dp(20),a.dp(18),a.dp(20),a.dp(18));
  heading=text(title,20,a.white);
  a.add(root,heading,-1,-2,0);a.gap(root,12);
  ScrollView scroll=new ScrollView(a);
  body=a.row(true);items=a.row(true);
  scroll.addView(body,-1,-2);
  a.add(root,scroll,-1,-2,1);
  actions=a.row(false);
  a.gap(root,16);a.add(root,actions,-1,-2,0);
  setContentView(root);style(a,this);
 }
 TextView text(String s,int size,int color){
  TextView v=a.label(s,size,color);
  v.setSingleLine(false);v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  v.setLineSpacing(a.dp(3),1);return v;
 }
 GlideDialog message(String msg){
  a.add(body,text(msg,14,a.muted),-1,-2,0);return this;
 }
 GlideDialog code(String code){
  TextView v=a.label(code,28,a.mint);v.setLetterSpacing(.11f);
  v.setBackground(a.box(0xff1b3534,18));a.add(body,v,-1,62,0);a.gap(body,12);
  return this;
 }
 GlideDialog extra(View v){
  a.gap(body,10);a.add(body,v,-1,-2,0);return this;
 }
 GlideDialog choices(String[] names,int last,DialogInterface.OnClickListener selected){
  if(items.getParent()==null){
   if(body.getChildCount()>0)a.gap(body,10);
   a.add(body,items,-1,-2,0);
  }
  if(Arrays.equals(shown,names)&&last==recent)return this;
  shown=names;recent=last;
  items.removeAllViews();
  for(int i=0;i<names.length;i++){
   final int index=i;
   boolean previous=i==last;
   LinearLayout row=a.row(false);
   row.setPadding(a.dp(15),a.dp(10),a.dp(14),a.dp(10));
   row.setBackground(a.box(a.panel,18));
   row.setMinimumHeight(a.dp(56));
   View icon=new View(a);
   GradientDrawable outline=a.box(Color.TRANSPARENT,4);
   outline.setStroke(a.dp(2),previous?a.mint:a.muted);icon.setBackground(outline);
   a.add(row,icon,a.receive?16:24,a.receive?25:18,0);a.gap(row,13);
   LinearLayout labels=a.row(true);
   TextView name=text(names[i],16,a.white);
   name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
   a.add(labels,name,-1,-2,0);
   if(previous)a.add(labels,text(a.receive?"上次选择":"上次连接",12,a.mint),-1,-2,0);
   a.add(row,labels,0,-2,1);a.gap(row,8);a.add(row,a.label("›",21,a.muted),16,-2,0);
   row.setOnClickListener(v->{dismiss();selected.onClick(this,index);});
   if(i>0)a.gap(items,7);
   a.add(items,row,-1,-2,0);
  }
  return this;
 }
 GlideDialog action(String caption,int id,boolean destructive,DialogInterface.OnClickListener click){
  boolean primary=id==BUTTON_POSITIVE;
  TextView b=a.label(caption,15,destructive?0xffffb1a9:primary?a.bg:a.white);
  if(primary)primaryButton=b;
  if(id==BUTTON_NEGATIVE)negativeButton=b;
  b.setSingleLine(false);b.setMinimumHeight(a.dp(46));
  b.setPadding(a.dp(5),a.dp(5),a.dp(5),a.dp(5));
  b.setBackground(a.box(destructive?0xff452a2b:primary?a.mint:a.panel,22));
  b.setOnClickListener(v->{dismiss();if(click!=null)click.onClick(this,id);});
  if(actions.getChildCount()>0)a.gap(actions,9);
  a.add(actions,b,0,-2,primary?1.55f:1);
  return this;
 }
 // Forms keep the dialog open when validation fails.
 GlideDialog submit(String caption,View.OnClickListener onSubmit){
  positive(caption,null);
  primaryButton.setOnClickListener(onSubmit);
  return this;
 }
 GlideDialog danger(String s,DialogInterface.OnClickListener click){return action(s,BUTTON_POSITIVE,true,click);}
 GlideDialog positive(String s,DialogInterface.OnClickListener click){return action(s,BUTTON_POSITIVE,false,click);}
 GlideDialog negative(String s,DialogInterface.OnClickListener click){return action(s,BUTTON_NEGATIVE,false,click);}
 GlideDialog alternate(String s,DialogInterface.OnClickListener click){
  TextView v=a.label(s,15,a.mint);
  v.setOnClickListener(b->{dismiss();click.onClick(this,BUTTON_NEUTRAL);});
  extra(v);v.setMinimumHeight(a.dp(44));return this;
 }
 GlideDialog cancelAction(DialogInterface.OnCancelListener cancel){
  setOnCancelListener(cancel);return negative("取消",(d,i)->cancel.onCancel(d));
 }
 GlideDialog requireDecision(){setCancelable(false);return this;}
 GlideDialog open(){
  Dialog parent=a.settings;
  boolean restore=parent!=null&&parent.isShowing();
  if(restore)parent.dismiss();
  a.dialogs.add(this);
  setOnDismissListener(d->{
   a.dialogs.remove(this);
   if(afterDismiss!=null)afterDismiss.run();
   if(restore&&a.settings==parent&&a.visible&&!a.isFinishing()&&!a.isDestroyed())parent.show();
  });
  show();return this;
 }
}

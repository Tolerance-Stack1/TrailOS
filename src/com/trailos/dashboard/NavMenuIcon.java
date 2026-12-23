package com.trailos.dashboard;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Original simple, high-contrast navigation glyphs. */
final class NavMenuIcon extends View {
    private final int glyph,color;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    NavMenuIcon(Context c,int glyph,int color){super(c);this.glyph=glyph;this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    private void path(Canvas c,float... xy){Path p=new Path();p.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);c.drawPath(p,paint);}
    @Override protected void onDraw(Canvas c){
        float scale=Math.min(getWidth(),getHeight())/32f;c.save();c.translate((getWidth()-32*scale)/2,(getHeight()-32*scale)/2);c.scale(scale,scale);
        paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.4f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        switch(glyph){
            case 0:c.drawCircle(13,13,8,paint);path(c,19,19,28,28);break;
            case 1:path(c,3,15,16,4,29,15);path(c,7,13,7,28,13,28,13,19,19,19,19,28,25,28,25,13);break;
            case 2:c.drawRoundRect(3,10,29,27,3,3,paint);path(c,11,10,11,5,21,5,21,10);path(c,3,17,29,17);break;
            case 3:Path star=new Path();for(int i=0;i<10;i++){double angle=-Math.PI/2+i*Math.PI/5;float r=i%2==0?13:6;float x=16+(float)Math.cos(angle)*r,y=16+(float)Math.sin(angle)*r;if(i==0)star.moveTo(x,y);else star.lineTo(x,y);}star.close();c.drawPath(star,paint);break;
            case 4:c.drawCircle(16,16,12,paint);path(c,16,9,16,16,22,20);break;
            case 5:Path pin=new Path();pin.moveTo(16,29);pin.cubicTo(10,22,6,17,6,12);pin.cubicTo(6,-1,26,-1,26,12);pin.cubicTo(26,17,22,22,16,29);c.drawPath(pin,paint);c.drawCircle(16,12,3,paint);break;
            default:path(c,3,8,12,4,21,8,29,4,29,24,21,28,12,24,3,28,3,8);path(c,12,4,12,24);path(c,21,8,21,28);break;
        }c.restore();
    }
}

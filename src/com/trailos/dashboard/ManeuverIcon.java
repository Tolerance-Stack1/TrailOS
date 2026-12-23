package com.trailos.dashboard;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Original, large, high-contrast glyphs for the documented ORS maneuver types.
 * Roundabout and U-turn geometry is schematic; the accompanying text supplies the instruction.
 */
final class ManeuverIcon extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int type=-1;
    ManeuverIcon(Context context){super(context);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void setType(int value){if(type!=value){type=value;invalidate();}}
    static boolean supported(int type){return type>=0&&type<=13;}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);if(!supported(type))return;
        float side=Math.min(getWidth(),getHeight());if(side<=0)return;
        c.save();c.translate((getWidth()-side)/2f,(getHeight()-side)/2f);c.scale(side/48f,side/48f);
        paint.setColor(MainActivity.AMBER);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(4.3f);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        switch(type){
            case 0:case 1:
                if(type==0)mirror(c);
                path(c,13,40,13,22,36,22);tip(c,36,22,23,22);break;
            case 2:case 3:
                if(type==2)mirror(c);
                path(c,12,39,12,12,37,33);tip(c,37,33,12,12);break;
            case 4:case 5:
                if(type==4)mirror(c);
                path(c,17,40,17,25,35,8);tip(c,35,8,17,25);break;
            case 6:case 11:
                path(c,24,40,24,8);tip(c,24,8,24,22);break;
            case 7:case 8:
                c.drawCircle(24,22,13,paint);path(c,24,35,24,42);break;
            case 9:
                Path u=new Path();u.moveTo(12,40);u.lineTo(12,19);u.cubicTo(12,3,36,3,36,19);u.lineTo(36,37);c.drawPath(u,paint);tip(c,36,37,36,24);break;
            case 10:
                path(c,13,42,13,7);Path flag=new Path();flag.moveTo(13,9);flag.lineTo(36,9);flag.lineTo(29,18);flag.lineTo(36,26);flag.lineTo(13,26);flag.close();c.drawPath(flag,paint);break;
            case 12:case 13:
                if(type==12)mirror(c);
                path(c,19,41,19,30,33,9);tip(c,33,9,19,30);
                paint.setStrokeWidth(2.5f);path(c,19,30,10,12);break;
        }
        c.restore();
    }
    private void mirror(Canvas c){c.translate(48,0);c.scale(-1,1);}
    private void path(Canvas c,float... pts){
        Path p=new Path();p.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)p.lineTo(pts[i],pts[i+1]);c.drawPath(p,paint);
    }
    private void tip(Canvas c,float x,float y,float px,float py){
        double angle=Math.atan2(y-py,x-px);
        float a=(float)(x-12*Math.cos(angle-.65)),b=(float)(y-12*Math.sin(angle-.65));
        float d=(float)(x-12*Math.cos(angle+.65)),e=(float)(y-12*Math.sin(angle+.65));
        path(c,a,b,x,y,d,e);
    }
}

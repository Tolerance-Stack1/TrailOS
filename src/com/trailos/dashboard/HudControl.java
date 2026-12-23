package com.trailos.dashboard;
import android.graphics.*;
import android.view.View;
/** Original high-contrast touch controls for the map, sized by their containing layout. */
final class HudControl extends View {
    static final int PLUS=0,MINUS=1,CENTER=2,EXPAND=3;
    private final MainActivity activity;
    private final int type;
    private boolean expanded;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    HudControl(MainActivity activity,int type,String label,Runnable action){
        super(activity);this.activity=activity;this.type=type;
        setBackground(activity.shape(MainActivity.KEY,MainActivity.EDGE,10));
        setElevation(activity.dp(3));activity.click(this,label,action);setTooltipText(label);
    }
    void expanded(boolean value){if(expanded!=value){expanded=value;setContentDescription(value?"Show dashboard panels":"Expand map");setTooltipText(value?"Show dashboard panels":"Expand map");invalidate();}}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float d=Math.min(getWidth(),getHeight());if(d<=0)return;
        c.save();c.translate((getWidth()-d)/2,(getHeight()-d)/2);c.scale(d/48,d/48);
        p.setColor(type==CENTER?MainActivity.AMBER:MainActivity.TEXT);p.setStrokeWidth(2.8f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        if(type==PLUS||type==MINUS){c.drawLine(15,24,33,24,p);if(type==PLUS)c.drawLine(24,15,24,33,p);}
        else if(type==CENTER){c.drawCircle(24,24,9,p);c.drawLine(24,9,24,15,p);c.drawLine(24,33,24,39,p);c.drawLine(9,24,15,24,p);c.drawLine(33,24,39,24,p);p.setStyle(Paint.Style.FILL);c.drawCircle(24,24,3,p);}
        else for(int sx:new int[]{-1,1})for(int sy:new int[]{-1,1}){
            float x=24+sx*(expanded?5:12),y=24+sy*(expanded?5:12);
            Path corner=new Path();corner.moveTo(x,y+sy*(expanded?7:-7));corner.lineTo(x,y);corner.lineTo(x+sx*(expanded?7:-7),y);c.drawPath(corner,p);
        }
        c.restore();
    }
}

package com.trailos.dashboard;
import android.graphics.*;
import android.view.View;
/** Small original vector glyphs, paired with text labels. */
final class DockIcon extends View {
    private final String name;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final int color;
    DockIcon(MainActivity a,String name,int color){super(a);this.name=name;this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float d=Math.min(getWidth(),getHeight());if(d<=0)return;
        c.save();c.translate((getWidth()-d)/2,(getHeight()-d)/2);c.scale(d/24,d/24);
        p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        if("Navigate".equals(name)){
            Path path=new Path();path.moveTo(19.5f,3.5f);path.lineTo(15.2f,20.5f);path.lineTo(11.2f,13f);path.lineTo(3.5f,9.5f);path.close();c.drawPath(path,p);
        }else if("Apps".equals(name)){
            for(int y=0;y<2;y++)for(int x=0;x<2;x++)c.drawRoundRect(3+x*10,3+y*10,11+x*10,11+y*10,1.4f,1.4f,p);
        }else if("Settings".equals(name)){
            Path gear=new Path();for(int i=0;i<32;i++){double a=i*Math.PI/16;float r=(i%4==0||i%4==3)?8.0f:10f;float x=12+(float)Math.cos(a)*r,y=12+(float)Math.sin(a)*r;if(i==0)gear.moveTo(x,y);else gear.lineTo(x,y);}gear.close();c.drawPath(gear,p);c.drawCircle(12,12,3,p);
        }
        c.restore();
    }
}

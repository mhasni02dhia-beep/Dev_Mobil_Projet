package com.rentgo.app.adapters;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.rentgo.app.R;

import java.util.ArrayList;
import java.util.List;

/** Lightweight real-data horizontal bar chart, no invented values. */
public class TechnicalBarChart extends View {
    private final Paint barPaint=new Paint(Paint.ANTI_ALIAS_FLAG); private final Paint textPaint=new Paint(Paint.ANTI_ALIAS_FLAG); private final Paint valuePaint=new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF rect=new RectF(); private final List<String>labels=new ArrayList<>();private final List<Double>values=new ArrayList<>();
    public TechnicalBarChart(Context context){super(context);init(context);} public TechnicalBarChart(Context context,AttributeSet attrs){super(context,attrs);init(context);}
    private void init(Context context){barPaint.setColor(ContextCompat.getColor(context,R.color.light_secondary));textPaint.setColor(ContextCompat.getColor(context,R.color.text_primary));valuePaint.setColor(ContextCompat.getColor(context,R.color.text_secondary));textPaint.setTextSize(dp(13));valuePaint.setTextSize(dp(12));setMinimumHeight((int)dp(120));}
    private float dp(int value){return value*getResources().getDisplayMetrics().density;}
    public void setData(List<String> labels,List<Double>values){this.labels.clear();this.values.clear();if(labels!=null)this.labels.addAll(labels);if(values!=null)this.values.addAll(values);requestLayout();invalidate();}
    @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){int height=Math.max(1,values.size())*(int)dp(38)+(int)dp(12);setMeasuredDimension(resolveSize((int)dp(300),widthMeasureSpec),resolveSize(height,heightMeasureSpec));}
    @Override protected void onDraw(@NonNull Canvas canvas){super.onDraw(canvas);double max=0;for(Double value:values)max=Math.max(max,value==null?0:value);if(values.isEmpty()){canvas.drawText("Aucune donnée",dp(4),dp(24),textPaint);return;}float left=dp(110);float right=getWidth()-dp(70);float rowHeight=dp(36);for(int i=0;i<values.size();i++){double value=values.get(i)==null?0:values.get(i);float top=dp(6)+i*rowHeight;String label=i<labels.size()?labels.get(i):"";canvas.drawText(label,0,top+dp(14),textPaint);float width=max<=0?0:(float)((right-left)*(value/max));rect.set(left,top+dp(4),left+Math.max(2,width),top+dp(22));canvas.drawRoundRect(rect,dp(4),dp(4),barPaint);canvas.drawText(format(value),left+Math.max(2,width)+dp(4),top+dp(18),valuePaint);}}
    private String format(double value){return String.format(java.util.Locale.US,"%.2f",value);}
}

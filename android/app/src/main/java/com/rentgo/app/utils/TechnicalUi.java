package com.rentgo.app.utils;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Vehicle;

import java.util.ArrayList;
import java.util.List;

public final class TechnicalUi {
    private TechnicalUi(){ }
    public static LinearLayout vertical(Context context){LinearLayout layout=new LinearLayout(context);layout.setOrientation(LinearLayout.VERTICAL);int pad=UiDp(context,20);layout.setPadding(pad,pad,pad,pad);return layout;}
    private static int UiDp(Context context,int dp){return Math.round(dp*context.getResources().getDisplayMetrics().density);}
    public static TextInputEditText field(Context context,LinearLayout parent,String hint,String value){TextInputLayout layout=new TextInputLayout(context);layout.setHint(hint);TextInputEditText edit=new TextInputEditText(context);edit.setText(value==null?"":value);edit.setMaxLines(4);layout.addView(edit);parent.addView(layout);return edit;}
    public static String text(EditText field){return field==null||field.getText()==null?"":field.getText().toString().trim();}
    public static int integer(EditText field,int fallback){try{return Integer.parseInt(text(field).replace(',','.'));}catch(NumberFormatException e){return fallback;}}
    public static String number(EditText field,String fallback){String value=text(field).replace(',','.');return value.isEmpty()?fallback:value;}
    public static Spinner spinner(Context context,LinearLayout parent,String[] labels){Spinner spinner=new Spinner(context);ArrayAdapter<String>adapter=new ArrayAdapter<>(context,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);parent.addView(spinner);return spinner;}
    public static void setSelection(Spinner spinner,String value){if(value==null||spinner.getAdapter()==null)return;for(int i=0;i<spinner.getAdapter().getCount();i++)if(value.equals(spinner.getAdapter().getItem(i))){spinner.setSelection(i);return;}}
    public static void select(Spinner spinner,int position){if(spinner!=null&&position>=0&&position<spinner.getAdapter().getCount())spinner.setSelection(position);}

    public static void loadVehicles(Context context,Spinner spinner,Integer selectedId){ List<String>labels=new ArrayList<>();List<Integer>ids=new ArrayList<>();labels.add("Sélectionner un véhicule");ids.add(0);ApiClient.api().listVehicles(new java.util.HashMap<>()).enqueue(new SimpleCallback<List<Vehicle>>(vehicles -> { if(vehicles!=null)for(Vehicle vehicle:vehicles){labels.add(vehicle.displayName());ids.add(vehicle.id);}ArrayAdapter<String>adapter=new ArrayAdapter<>(context,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);if(selectedId!=null)for(int i=0;i<ids.size();i++)if(ids.get(i)==selectedId){spinner.setSelection(i);break;}spinner.setTag(ids); },message -> { })); }
    public static int vehicleId(Spinner spinner){if(spinner==null||spinner.getTag()==null)return 0;List<Integer>ids=(List<Integer>)spinner.getTag();int pos=spinner.getSelectedItemPosition();return pos>0&&pos<ids.size()?ids.get(pos):0;}
}

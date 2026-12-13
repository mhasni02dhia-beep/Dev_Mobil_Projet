package com.rentgo.app.admin;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.rentgo.app.R;
import com.rentgo.app.adapters.TechnicalCardAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.TechnicalModels;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.TechnicalUi;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminFuelActivity extends AppCompatActivity {
    private RecyclerView recycler; private android.view.View loading,empty,error; private android.widget.TextView summary; private final List<TechnicalModels.FuelRecord> current=new ArrayList<>();
    @Override protected void onCreate(Bundle savedInstanceState){super.onCreate(savedInstanceState);setContentView(R.layout.activity_admin_technical_list);MaterialToolbar toolbar=findViewById(R.id.toolbarTechnical);UiUtils.setupToolbar(this,toolbar,"Gestion du carburant");recycler=findViewById(R.id.recyclerTechnical);recycler.setLayoutManager(new LinearLayoutManager(this));loading=findViewById(R.id.loadingState);empty=findViewById(R.id.emptyState);error=findViewById(R.id.errorBanner);summary=findViewById(R.id.textTechnicalSummary);findViewById(R.id.btnAddTechnical).setOnClickListener(v->showForm(null));findViewById(R.id.btnScanTechnical).setVisibility(android.view.View.GONE);load();}
    @Override protected void onResume(){super.onResume();if(recycler!=null)load();}
    private void load(){StateViews.loading(loading,empty,error);Map<String,String>filters=new HashMap<>();ApiClient.api().technicalFuel(filters).enqueue(new SimpleCallback<List<TechnicalModels.FuelRecord>>(rows->{current.clear();if(rows!=null)current.addAll(rows);render();},message->StateViews.error(loading,empty,error,message,v->load())));ApiClient.api().technicalFuelStatistics(new HashMap<>()).enqueue(new SimpleCallback<Map<String,Object>>(stats->{if(stats!=null)summary.setText("Dépenses : "+UiUtils.money(String.valueOf(stats.get("total_amount")))+" · Litres/kWh totaux réels. Consommation moyenne dans rapports.");},message->summary.setText("Historique réel chargé.")));}
    private void render(){List<TechnicalCardAdapter.Item>items=new ArrayList<>();for(TechnicalModels.FuelRecord record:current){String volume="KWH".equals(record.unit)?record.kwh:record.liters;String title=(record.vehicle_name==null?"Véhicule":record.vehicle_name)+" · "+UiUtils.money(record.amount);String subtitle=DateUtils.toFrench(record.recorded_date)+" · "+volume+("KWH".equals(record.unit)?" kWh":" L")+" · km "+record.odometer_km;String meta="Prix unitaire "+record.unit_price+" · "+(record.station==null?"":record.station)+" · "+(record.is_full?"Plein complet":"Partiel")+(record.note==null||record.note.isEmpty()?"":" · "+record.note);items.add(new TechnicalCardAdapter.Item(record.id,title,subtitle,meta,record.unit,record));}if(items.isEmpty())StateViews.empty(loading,empty,error,"Aucun ravitaillement.",v->showForm(null));else StateViews.content(loading,empty,error);recycler.setAdapter(new TechnicalCardAdapter(items,new TechnicalCardAdapter.Actions(){@Override public void onEdit(TechnicalCardAdapter.Item item){showForm((TechnicalModels.FuelRecord)item.payload);}@Override public void onDelete(TechnicalCardAdapter.Item item){confirmDelete((TechnicalModels.FuelRecord)item.payload);}@Override public void onExtra(TechnicalCardAdapter.Item item){showForm(null);}}));}
    private void confirmDelete(TechnicalModels.FuelRecord record){new AlertDialog.Builder(this).setTitle("Supprimer").setMessage("Supprimer ce ravitaillement ?").setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.confirm,(d,w)->ApiClient.api().technicalFuelDelete(record.id).enqueue(new SimpleCallback<Void>(ignored->load(),message->toast(message)))).show();}
    private void showForm(TechnicalModels.FuelRecord existing){android.widget.LinearLayout form=TechnicalUi.vertical(this);Spinner vehicle=TechnicalUi.spinner(this,form,new String[]{"Sélectionner un véhicule"});vehicle.setTag(new ArrayList<Integer>());TechnicalUi.loadVehicles(this,vehicle,existing==null?null:existing.vehicle);EditText date=TechnicalUi.field(this,form,"Date JJ/MM/AAAA",existing==null?DateUtils.today():existing.recorded_date);date.setOnClickListener(v->DateUtils.pickDate(this,existing==null?DateUtils.today():existing.recorded_date,picked->date.setText(DateUtils.format(picked))));EditText odometer=TechnicalUi.field(this,form,"Kilométrage",existing==null?"":String.valueOf(existing.odometer_km));EditText volume=TechnicalUi.field(this,form,"Litres ou kWh",existing==null?"":(existing.unit!=null&&existing.unit.equals("KWH")?existing.kwh:existing.liters));Spinner unit=TechnicalUi.spinner(this,form,new String[]{"Litres","kWh"});unit.setSelection(existing!=null&&"KWH".equals(existing.unit)?1:0);EditText unitPrice=TechnicalUi.field(this,form,"Prix unitaire",existing==null?"":existing.unit_price);EditText amount=TechnicalUi.field(this,form,"Montant (DT, optionnel)",existing==null?"":existing.amount);EditText station=TechnicalUi.field(this,form,"Station-service",existing==null?"":existing.station);Switch full=new Switch(this);full.setText("Plein complet");full.setChecked(existing==null||existing.is_full);form.addView(full);EditText note=TechnicalUi.field(this,form,"Note",existing==null?"":existing.note);AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(existing==null?"Ajouter un ravitaillement":"Modifier").setView(form).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,(d,w)->{});AlertDialog dialog=builder.create();dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{int vehicleId=TechnicalUi.vehicleId(vehicle);if(vehicleId<=0){toast("Véhicule requis.");return;}Map<String,Object>body=new HashMap<>();body.put("vehicle",vehicleId);body.put("recorded_date",TechnicalUi.text(date));body.put("odometer_km",TechnicalUi.integer(odometer,0));body.put("volume",TechnicalUi.number(volume,"0"));body.put("unit",unit.getSelectedItemPosition()==1?"KWH":"LITERS");body.put("unit_price",TechnicalUi.number(unitPrice,"0"));if(!TechnicalUi.text(amount).isEmpty())body.put("amount",TechnicalUi.number(amount,"0"));body.put("station",TechnicalUi.text(station));body.put("is_full",full.isChecked());body.put("note",TechnicalUi.text(note));retrofit2.Call<TechnicalModels.FuelRecord>call=existing==null?ApiClient.api().technicalFuelCreate(body):ApiClient.api().technicalFuelUpdate(existing.id,body);call.enqueue(new SimpleCallback<TechnicalModels.FuelRecord>(saved->{dialog.dismiss();load();},message->toast(message)));}));dialog.show();}
    private void toast(String message){android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}
}

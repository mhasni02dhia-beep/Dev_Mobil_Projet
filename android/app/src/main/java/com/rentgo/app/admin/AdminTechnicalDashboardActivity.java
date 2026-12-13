package com.rentgo.app.admin;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.adapters.TechnicalBarChart;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.TechnicalModels;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AdminTechnicalDashboardActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle savedInstanceState){super.onCreate(savedInstanceState);setContentView(R.layout.activity_admin_technical_dashboard);UiUtils.setupToolbar(this,findViewById(R.id.toolbarTechnical),"Gestion technique et maintenance");findViewById(R.id.btnTechnicalReload).setOnClickListener(v->load());load();}
    @Override protected void onResume(){super.onResume();if(findViewById(R.id.chartMonthly)!=null)load();}
    private void load(){ApiClient.api().technicalDashboard().enqueue(new SimpleCallback<TechnicalModels.Dashboard>(this::render,message->((TextView)findViewById(R.id.textTechnicalSummary)).setText(message)));ApiClient.api().technicalReports().enqueue(new SimpleCallback<Map<String,Object>>(report->{if(report==null)return;((TextView)findViewById(R.id.textTechnicalReport)).setText("Rapports réels · "+value(report.get("currency"),"DT")+" · "+String.valueOf(report.get("monthly")).substring(0,Math.min(120,String.valueOf(report.get("monthly")).length())));},message->{ }));}
    private void render(TechnicalModels.Dashboard d){if(d==null)return;((TextView)findViewById(R.id.textTechnicalSummary)).setText("Véhicules suivis "+d.vehicles_tracked+" · visites expirées "+d.inspections_expired+" · bientôt expirées "+d.inspections_expiring+" · pannes en cours "+d.repairs_in_progress+" · immobilisés "+d.vehicles_immobilized+" · accidents ouverts "+d.accidents_open+" · stock faible "+d.parts_low_stock);money(R.id.textFuelExpenses,"Carburant",d.fuel_expenses);money(R.id.textRepairExpenses,"Réparations",d.repair_expenses);money(R.id.textAccidentExpenses,"Accidents",d.accident_expenses);money(R.id.textTotalExpenses,"Total technique",d.technical_expenses_total);List<String>monthLabels=new ArrayList<>();List<Double>monthValues=new ArrayList<>();for(Map<String,Object>row:d.monthly){monthLabels.add(value(row.get("month"),""));monthValues.add(number(row.get("total")));}((TechnicalBarChart)findViewById(R.id.chartMonthly)).setData(monthLabels,monthValues);List<String>vehicleLabels=new ArrayList<>();List<Double>vehicleValues=new ArrayList<>();for(Map<String,Object>row:d.by_vehicle){vehicleLabels.add(value(row.get("vehicle_name"),""));vehicleValues.add(number(row.get("total")));}((TechnicalBarChart)findViewById(R.id.chartByVehicle)).setData(vehicleLabels,vehicleValues);List<String>consumptionLabels=new ArrayList<>();List<Double>consumptionValues=new ArrayList<>();for(Map<String,Object>row:d.consumption){Object avg=row.get("average_consumption_per_100km");if(avg==null)continue;consumptionLabels.add(value(row.get("vehicle_name"),"")+" /100 km");consumptionValues.add(number(avg));}((TechnicalBarChart)findViewById(R.id.chartConsumption)).setData(consumptionLabels,consumptionValues);}
    private void money(int id,String label,double amount){((TextView)findViewById(id)).setText(label+"\n"+UiUtils.money(String.valueOf(amount)));}
    private String value(Object raw,String fallback){return raw==null||String.valueOf(raw).isEmpty()?fallback:String.valueOf(raw);}
    private double number(Object raw){if(raw==null)return 0;try{return Double.parseDouble(String.valueOf(raw));}catch(NumberFormatException e){return 0;}}
}

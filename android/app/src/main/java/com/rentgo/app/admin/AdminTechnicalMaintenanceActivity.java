package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;

/** Single entry point with six independent technical submodules. */
public class AdminTechnicalMaintenanceActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle savedInstanceState) { super.onCreate(savedInstanceState); setContentView(R.layout.activity_admin_technical_maintenance); bind(R.id.btnTechnicalFuel,AdminFuelActivity.class); bind(R.id.btnTechnicalInspections,AdminInspectionsActivity.class); bind(R.id.btnTechnicalParts,AdminPartsActivity.class); bind(R.id.btnTechnicalRepairs,AdminRepairsActivity.class); bind(R.id.btnTechnicalAccidents,AdminAccidentsActivity.class); bind(R.id.btnTechnicalDashboard,AdminTechnicalDashboardActivity.class); }
    private void bind(int id,Class<?> target){findViewById(id).setOnClickListener(v -> startActivity(new Intent(this,target)));}
}

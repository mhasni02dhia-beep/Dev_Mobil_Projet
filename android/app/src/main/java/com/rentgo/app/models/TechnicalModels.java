package com.rentgo.app.models;

import java.util.ArrayList;
import java.util.List;

/** Additive Gson models for fleet technical maintenance. */
public final class TechnicalModels {
    private TechnicalModels() { }

    public static class FuelRecord {
        public int id;
        public Integer vehicle;
        public String vehicle_name;
        public String recorded_date;
        public int odometer_km;
        public String liters = "0";
        public String kwh = "0";
        public String unit = "LITERS";
        public String unit_price = "0";
        public String amount = "0";
        public String station;
        public boolean is_full;
        public String note;
        public Integer created_by;
        public String created_by_name;
        public String created_at;
        public String updated_at;
    }

    public static class InspectionAttachment {
        public int id;
        public int inspection;
        public String file;
        public String kind = "DOCUMENT";
        public String caption;
        public Integer uploaded_by;
        public String created_at;
    }

    public static class TechnicalInspection {
        public int id;
        public Integer vehicle;
        public String vehicle_name;
        public String visit_date;
        public String expiration_date;
        public String control_center;
        public String result;
        public String status = "A_REVOIR";
        public String status_display;
        public String effective_status;
        public boolean is_valid;
        public int days_remaining;
        public String cost = "0";
        public int odometer_km;
        public String comment;
        public List<Integer> alert_days = new ArrayList<>();
        public List<InspectionAttachment> attachments = new ArrayList<>();
        public Integer created_by;
        public String created_by_name;
        public String created_at;
        public String updated_at;
    }

    public static class SparePart {
        public int id;
        public String name;
        public String reference;
        public String category;
        public String description;
        public String quantity_available = "0";
        public String quantity_minimum = "0";
        public String unit_price = "0";
        public String purchase_price = "0";
        public String purchase_unit_price = "0";
        public String supplier;
        public String purchase_date;
        public String storage_location;
        public Integer owner;
        public String owner_name;
        public Integer created_by;
        public String created_by_name;
        public boolean is_low_stock;
        public String total_stock_value = "0";
        public String created_at;
        public String updated_at;
    }

    public static class StockMovement {
        public int id;
        public int part;
        public String part_name;
        public String part_reference;
        public String movement_type;
        public String movement_type_display;
        public String quantity = "0";
        public String unit_cost = "0";
        public String reference;
        public String note;
        public Integer vehicle;
        public String vehicle_name;
        public Integer reservation;
        public Integer repair;
        public Integer created_by;
        public String created_by_name;
        public String created_at;
        public String updated_at;
    }

    public static class RepairPart {
        public int id;
        public int repair;
        public int part;
        public String part_name;
        public String part_reference;
        public Integer vehicle;
        public String quantity = "0";
        public String unit_cost = "0";
        public String total_cost = "0";
        public String note;
        public Integer recorded_by;
        public String created_at;
        public String updated_at;
    }

    public static class RepairAttachment {
        public int id;
        public int repair;
        public String file;
        public String caption;
        public Integer uploaded_by;
        public String created_at;
    }

    public static class Repair {
        public int id;
        public Integer vehicle;
        public String vehicle_name;
        public String declared_at;
        public int odometer_km;
        public String repair_type;
        public String description;
        public String severity = "MEDIUM";
        public String severity_display;
        public String status = "DECLARED";
        public String status_display;
        public String photos;
        public String garage;
        public String mechanic;
        public String estimated_cost = "0";
        public String actual_cost = "0";
        public String parts_cost = "0";
        public String total_cost = "0";
        public String repair_started_at;
        public String repair_finished_at;
        public String comment;
        public boolean is_vehicle_immobilized;
        public Integer accident;
        public List<RepairPart> parts_used = new ArrayList<>();
        public List<RepairAttachment> attachments = new ArrayList<>();
        public Integer created_by;
        public String created_by_name;
        public String created_at;
        public String updated_at;
    }

    public static class AccidentAttachment {
        public int id;
        public int accident;
        public String file;
        public String kind = "DOCUMENT";
        public String caption;
        public Integer uploaded_by;
        public String created_at;
    }

    public static class Accident {
        public int id;
        public Integer vehicle;
        public String vehicle_name;
        public String occurred_at;
        public String location;
        public int odometer_km;
        public String circumstances;
        public String driver;
        public String third_parties;
        public String third_party_contact;
        public String material_damage;
        public String damage_level = "MINOR";
        public String damage_level_display;
        public String estimated_cost = "0";
        public String actual_cost = "0";
        public String insurance;
        public String claim_number;
        public String garage;
        public String status = "DECLARED";
        public String status_display;
        public String comment;
        public List<AccidentAttachment> attachments = new ArrayList<>();
        public Integer created_by;
        public String created_by_name;
        public String created_at;
        public String updated_at;
    }

    public static class Dashboard {
        public int vehicles_tracked;
        public int inspections_expired;
        public int inspections_expiring;
        public int repairs_in_progress;
        public int vehicles_immobilized;
        public int accidents_open;
        public int parts_low_stock;
        public double fuel_expenses;
        public double repair_expenses;
        public double accident_expenses;
        public double technical_expenses_total;
        public List<java.util.Map<String, Object>> monthly = new ArrayList<>();
        public List<java.util.Map<String, Object>> by_vehicle = new ArrayList<>();
        public List<java.util.Map<String, Object>> consumption = new ArrayList<>();
        public java.util.Map<String, Object> fuel;
        public String currency = "DT";
    }
}

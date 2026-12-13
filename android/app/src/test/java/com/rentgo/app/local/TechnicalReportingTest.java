package com.rentgo.app.local;

import com.rentgo.app.models.TechnicalModels;
import com.rentgo.app.models.Vehicle;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TechnicalReportingTest {
    @Test
    public void consumptionCountsPartialFillsAndOnlyReliableIncreasingOdometer() {
        Vehicle vehicle = vehicle("PETROL");
        List<TechnicalModels.FuelRecord> records = Arrays.asList(
                fuel(1, "2026-01-01", 1000, "50", true),
                fuel(2, "2026-01-02", 1050, "10", false),
                fuel(3, "2026-01-03", 1100, "50", true));
        List<Map<String, Object>> output = TechnicalReporting.consumption(Arrays.asList(vehicle), records);
        assertEquals(1, output.size());
        @SuppressWarnings("unchecked") List<Map<String, Object>> rows = (List<Map<String, Object>>) output.get(0).get("rows");
        assertEquals(1, rows.size());
        assertEquals(100, rows.get(0).get("distance_km"));
        assertEquals(60.0, (Double) rows.get(0).get("volume"), 0.0001);
        assertEquals(60.0, (Double) rows.get(0).get("consumption_per_100km"), 0.0001);
        assertEquals(60.0, (Double) output.get(0).get("average_consumption_per_100km"), 0.0001);
    }

    @Test
    public void invalidOdometerDoesNotInventConsumptionAndKwhUsesKwhVolume() {
        Vehicle petrol = vehicle("PETROL");
        List<Map<String, Object>> invalid = TechnicalReporting.consumption(Arrays.asList(petrol), Arrays.asList(
                fuel(1, "2026-01-01", 1000, "50", true), fuel(2, "2026-01-02", 1000, "50", true)));
        @SuppressWarnings("unchecked") List<Map<String, Object>> invalidRows = (List<Map<String, Object>>) invalid.get(0).get("rows");
        assertTrue(invalidRows.isEmpty()); assertNull(invalid.get(0).get("average_consumption_per_100km"));

        Vehicle electric = vehicle("ELECTRIC"); electric.id = 2;
        TechnicalModels.FuelRecord first = fuel(3, "2026-01-01", 100, "0", true); first.vehicle = electric.id; first.unit = "KWH"; first.kwh = "20"; first.liters = "0";
        TechnicalModels.FuelRecord last = fuel(4, "2026-01-02", 150, "0", true); last.vehicle = electric.id; last.unit = "KWH"; last.kwh = "15"; last.liters = "0";
        List<Map<String, Object>> kwh = TechnicalReporting.consumption(Arrays.asList(electric), Arrays.asList(first, last));
        @SuppressWarnings("unchecked") List<Map<String, Object>> kwhRows = (List<Map<String, Object>>) kwh.get(0).get("rows");
        assertEquals(1, kwhRows.size()); assertEquals(30.0, (Double) kwhRows.get(0).get("consumption_per_100km"), 0.0001); assertEquals("KWH", kwh.get(0).get("unit"));
    }

    @Test
    public void reportsReturnsRealEmptySectionsNotInventedValues() {
        Map<String, Object> report = TechnicalReporting.reports(new LocalDatabase(), new ArrayList<>(), "2026-12-09");
        assertEquals("DT", report.get("currency")); assertTrue(((List<?>) report.get("monthly")).isEmpty()); assertTrue(((List<?>) report.get("by_vehicle")).isEmpty()); assertTrue(((List<?>) report.get("consumption")).isEmpty());
        @SuppressWarnings("unchecked") Map<String, Object> expenses = (Map<String, Object>) report.get("expenses"); assertEquals(0.0, expenses.get("total"));
    }

    private static Vehicle vehicle(String fuel) { Vehicle vehicle = new Vehicle(); vehicle.id = 1; vehicle.full_name = "Test vehicle"; vehicle.fuel = fuel; return vehicle; }
    private static TechnicalModels.FuelRecord fuel(int id, String date, int odometer, String volume, boolean full) { TechnicalModels.FuelRecord record = new TechnicalModels.FuelRecord(); record.id = id; record.vehicle = 1; record.recorded_date = date; record.odometer_km = odometer; record.liters = volume; record.kwh = "0"; record.unit = "LITERS"; record.is_full = full; return record; }
}

package com.rentgo.app.local;

import com.rentgo.app.models.TechnicalModels;
import com.rentgo.app.models.Vehicle;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure real-data reporting shared by offline technical dashboard and reports. */
public final class TechnicalReporting {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private TechnicalReporting() { }

    public static BigDecimal safe(String value) {
        if (value == null || value.trim().isEmpty()) return ZERO;
        try { return new BigDecimal(value.trim()); }
        catch (NumberFormatException e) { return ZERO; }
    }

    public static String money(Map<String, BigDecimal[]> map, int index, String key) {
        BigDecimal[] value = map.get(key);
        return value == null ? "0" : value[index].toPlainString();
    }

    public static List<Map<String, Object>> consumption(List<Vehicle> vehicles, List<TechnicalModels.FuelRecord> records) {
        List<Map<String, Object>> output = new ArrayList<>();
        if (vehicles == null) return output;
        List<TechnicalModels.FuelRecord> source = records == null ? new ArrayList<>() : records;
        for (Vehicle vehicle : vehicles) {
            if (vehicle == null) continue;
            boolean kwh = "ELECTRIC".equalsIgnoreCase(vehicle.fuel);
            String unit = kwh ? "KWH" : "LITERS";
            List<TechnicalModels.FuelRecord> matching = new ArrayList<>();
            for (TechnicalModels.FuelRecord record : source) {
                if (record == null || record.vehicle == null || record.vehicle != vehicle.id) continue;
                if (!unit.equals(record.unit)) continue;
                if (record.recorded_date == null || record.recorded_date.isEmpty()) continue;
                matching.add(record);
            }
            Collections.sort(matching, new Comparator<TechnicalModels.FuelRecord>() {
                @Override public int compare(TechnicalModels.FuelRecord a, TechnicalModels.FuelRecord b) {
                    int date = a.recorded_date.compareTo(b.recorded_date); return date != 0 ? date : Integer.compare(a.id, b.id);
                }
            });
            List<Map<String, Object>> rows = new ArrayList<>();
            BigDecimal accumulated = ZERO; Integer lastFullOdometer = null;
            for (TechnicalModels.FuelRecord record : matching) {
                BigDecimal volume = safe(kwh ? record.kwh : record.liters);
                if (record.is_full) {
                    if (lastFullOdometer != null) {
                        int distance = record.odometer_km - lastFullOdometer;
                        BigDecimal totalVolume = accumulated.add(volume);
                        if (distance > 0 && totalVolume.compareTo(ZERO) > 0) {
                            BigDecimal rate = totalVolume.divide(BigDecimal.valueOf(distance), 12, RoundingMode.HALF_UP)
                                    .multiply(HUNDRED).setScale(4, RoundingMode.HALF_UP);
                            Map<String, Object> row = new HashMap<>();
                            row.put("date", record.recorded_date); row.put("distance_km", distance);
                            row.put("volume", totalVolume.doubleValue()); row.put("consumption_per_100km", rate.doubleValue());
                            rows.add(row);
                        }
                    }
                    accumulated = ZERO; lastFullOdometer = record.odometer_km;
                } else if (lastFullOdometer != null) accumulated = accumulated.add(volume);
            }
            int totalDistance = 0; BigDecimal totalVolume = ZERO;
            for (Map<String, Object> row : rows) {
                int distance = ((Number) row.get("distance_km")).intValue();
                totalDistance += distance; totalVolume = totalVolume.add(new BigDecimal(String.valueOf(row.get("volume"))));
            }
            Map<String, Object> vehicleRow = new HashMap<>();
            vehicleRow.put("vehicle_id", vehicle.id); vehicleRow.put("vehicle_name", vehicle.full_name == null ? "" : vehicle.full_name);
            vehicleRow.put("unit", unit); vehicleRow.put("rows", rows);
            vehicleRow.put("average_consumption_per_100km", totalDistance > 0
                    ? totalVolume.divide(BigDecimal.valueOf(totalDistance), 12, RoundingMode.HALF_UP).multiply(HUNDRED).setScale(4, RoundingMode.HALF_UP).doubleValue()
                    : null);
            output.add(vehicleRow);
        }
        return output;
    }

    public static Map<String, Object> fuelSummary(List<Vehicle> vehicles, List<TechnicalModels.FuelRecord> records) {
        BigDecimal total = ZERO; BigDecimal liters = ZERO; BigDecimal kwh = ZERO;
        Map<Integer, BigDecimal[]> perVehicle = new HashMap<>(); Map<String, BigDecimal[]> monthly = new HashMap<>();
        Map<Integer, String> vehicleNames = new HashMap<>();
        if (vehicles != null) for (Vehicle vehicle : vehicles) if (vehicle != null) vehicleNames.put(vehicle.id, vehicle.full_name == null ? "" : vehicle.full_name);
        if (records != null) for (TechnicalModels.FuelRecord record : records) {
            if (record == null || record.vehicle == null || !vehicleNames.containsKey(record.vehicle)) continue;
            BigDecimal amount = safe(record.amount); total = total.add(amount); liters = liters.add(safe(record.liters)); kwh = kwh.add(safe(record.kwh));
            int id = record.vehicle;
            BigDecimal[] pv = perVehicle.get(id); if (pv == null) { pv = new BigDecimal[]{ZERO, ZERO, ZERO, ZERO}; perVehicle.put(id, pv); }
            pv[0] = pv[0].add(amount); pv[1] = pv[1].add(safe(record.liters)); pv[2] = pv[2].add(safe(record.kwh)); pv[3] = pv[3].add(BigDecimal.ONE);
            if (record.recorded_date != null && record.recorded_date.length() >= 7) {
                String key = record.recorded_date.substring(0, 7); BigDecimal[] mv = monthly.get(key); if (mv == null) { mv = new BigDecimal[]{ZERO, ZERO, ZERO}; monthly.put(key, mv); }
                mv[0] = mv[0].add(amount); mv[1] = mv[1].add(safe(record.liters)).add(safe(record.kwh)); mv[2] = mv[2].add(BigDecimal.ONE);
            }
        }
        List<Map<String, Object>> perVehicleRows = new ArrayList<>();
        for (Map.Entry<Integer, BigDecimal[]> entry : perVehicle.entrySet()) { BigDecimal[] value = entry.getValue(); Map<String, Object> row = new HashMap<>(); row.put("vehicle_id", entry.getKey()); row.put("vehicle_name", vehicleNames.get(entry.getKey())); row.put("amount", value[0].doubleValue()); row.put("liters", value[1].doubleValue()); row.put("kwh", value[2].doubleValue()); row.put("records", value[3].intValue()); perVehicleRows.add(row); }
        List<Map<String, Object>> monthlyRows = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> entry : monthly.entrySet()) { Map<String, Object> row = new HashMap<>(); row.put("month", entry.getKey()); row.put("amount", entry.getValue()[0].doubleValue()); row.put("volume", entry.getValue()[1].doubleValue()); row.put("records", entry.getValue()[2].intValue()); monthlyRows.add(row); }
        Collections.sort(monthlyRows, new Comparator<Map<String, Object>>() { @Override public int compare(Map<String, Object> a, Map<String, Object> b) { return String.valueOf(a.get("month")).compareTo(String.valueOf(b.get("month"))); } });
        Map<String, Object> result = new HashMap<>(); result.put("total_amount", total.doubleValue()); result.put("total_liters", liters.doubleValue()); result.put("total_kwh", kwh.doubleValue()); result.put("monthly", monthlyRows); result.put("per_vehicle", perVehicleRows); return result;
    }

    public static Map<String, Object> reports(LocalDatabase db, List<Vehicle> vehicles, String today) {
        List<Vehicle> scope = vehicles == null ? new ArrayList<>() : vehicles; List<Integer> vehicleIds = new ArrayList<>(); Map<Integer, String> names = new HashMap<>(); for (Vehicle vehicle : scope) if (vehicle != null) { vehicleIds.add(vehicle.id); names.put(vehicle.id, vehicle.full_name == null ? "" : vehicle.full_name); }
        List<TechnicalModels.FuelRecord> fuelRecords = new ArrayList<>(); BigDecimal fuelTotal = ZERO; Map<String, BigDecimal[]> monthly = new HashMap<>(); Map<Integer, BigDecimal[]> perVehicle = new HashMap<>();
        if (db != null && db.technicalFuel != null) for (TechnicalModels.FuelRecord record : db.technicalFuel) { if (record == null || record.vehicle == null || !vehicleIds.contains(record.vehicle)) continue; fuelRecords.add(record); BigDecimal amount = safe(record.amount); fuelTotal = fuelTotal.add(amount); String key = record.recorded_date == null || record.recorded_date.length() < 7 ? today.substring(0, 7) : record.recorded_date.substring(0, 7); monthlyBucket(monthly, key, 3)[0] = monthlyBucket(monthly, key, 3)[0].add(amount); perVehicleBucket(perVehicle, record.vehicle)[0] = perVehicleBucket(perVehicle, record.vehicle)[0].add(amount); }
        BigDecimal repairTotal = ZERO; int repairsInProgress = 0;
        if (db != null && db.technicalRepairs != null) for (TechnicalModels.Repair repair : db.technicalRepairs) { if (repair == null || repair.vehicle == null || !vehicleIds.contains(repair.vehicle)) continue; BigDecimal amount = safe(repair.actual_cost); repairTotal = repairTotal.add(amount); String declaredKey = repair.declared_at == null || repair.declared_at.length() < 7 ? today.substring(0, 7) : repair.declared_at.substring(0, 7); String key = repair.repair_finished_at != null && !repair.repair_finished_at.isEmpty() && repair.repair_finished_at.length() >= 7 ? repair.repair_finished_at.substring(0, 7) : declaredKey; monthlyBucket(monthly, key, 3)[1] = monthlyBucket(monthly, key, 3)[1].add(amount); perVehicleBucket(perVehicle, repair.vehicle)[1] = perVehicleBucket(perVehicle, repair.vehicle)[1].add(amount); if ("DECLARED".equals(repair.status) || "DIAGNOSIS".equals(repair.status) || "IN_REPAIR".equals(repair.status) || "WAITING_PARTS".equals(repair.status)) repairsInProgress++; }
        BigDecimal accidentTotal = ZERO; int accidentsOpen = 0;
        if (db != null && db.technicalAccidents != null) for (TechnicalModels.Accident accident : db.technicalAccidents) { if (accident == null || accident.vehicle == null || !vehicleIds.contains(accident.vehicle)) continue; BigDecimal amount = safe(accident.actual_cost).compareTo(ZERO) > 0 ? safe(accident.actual_cost) : safe(accident.estimated_cost); accidentTotal = accidentTotal.add(amount); String key = accident.occurred_at == null || accident.occurred_at.length() < 7 ? today.substring(0, 7) : accident.occurred_at.substring(0, 7); monthlyBucket(monthly, key, 3)[2] = monthlyBucket(monthly, key, 3)[2].add(amount); perVehicleBucket(perVehicle, accident.vehicle)[2] = perVehicleBucket(perVehicle, accident.vehicle)[2].add(amount); if (!"CLOSED".equals(accident.status)) accidentsOpen++; }
        int inspectionsExpired = 0; int inspectionsExpiring = 0;
        if (db != null && db.technicalInspections != null) for (TechnicalModels.TechnicalInspection inspection : db.technicalInspections) { if (inspection == null || inspection.vehicle == null || !vehicleIds.contains(inspection.vehicle) || inspection.expiration_date == null) continue; if (inspection.expiration_date.compareTo(today) < 0 || "EXPIRE".equals(inspection.status)) inspectionsExpired++; else if ("VALIDE".equals(inspection.status) && inspection.expiration_date.compareTo(today) >= 0 && inspection.days_remaining <= 30) inspectionsExpiring++; }
        int partsLow = 0; if (db != null && db.technicalParts != null) for (TechnicalModels.SparePart part : db.technicalParts) if (part != null && part.is_low_stock) partsLow++; // Local caller refreshes real stock flags.
        List<Map<String, Object>> monthlyRows = new ArrayList<>(); List<String> monthKeys = new ArrayList<>(monthly.keySet()); Collections.sort(monthKeys); for (String key : monthKeys) { BigDecimal[] value = monthly.get(key); BigDecimal total = value[0].add(value[1]).add(value[2]); Map<String, Object> row = new HashMap<>(); row.put("month", key); row.put("fuel", value[0].doubleValue()); row.put("repairs", value[1].doubleValue()); row.put("accidents", value[2].doubleValue()); row.put("total", total.doubleValue()); monthlyRows.add(row); }
        List<Map<String, Object>> vehicleRows = new ArrayList<>(); for (Integer id : vehicleIds) { BigDecimal[] value = perVehicle.get(id); if (value == null) continue; BigDecimal total = value[0].add(value[1]).add(value[2]); Map<String, Object> row = new HashMap<>(); row.put("vehicle_id", id); row.put("vehicle_name", names.get(id)); row.put("fuel", value[0].doubleValue()); row.put("repairs", value[1].doubleValue()); row.put("accidents", value[2].doubleValue()); row.put("total", total.doubleValue()); vehicleRows.add(row); }
        Map<String, Object> expenses = new HashMap<>(); expenses.put("fuel", fuelTotal.doubleValue()); expenses.put("repairs", repairTotal.doubleValue()); expenses.put("accidents", accidentTotal.doubleValue()); expenses.put("total", fuelTotal.add(repairTotal).add(accidentTotal).doubleValue());
        Map<String, Object> result = new HashMap<>(); result.put("currency", "DT"); result.put("generated_at", LocalRentGoStore.timestamp()); result.put("monthly", monthlyRows); result.put("by_vehicle", vehicleRows); result.put("fuel", fuelSummary(scope, fuelRecords)); result.put("consumption", consumption(scope, fuelRecords)); result.put("expenses", expenses); result.put("inspection_alerts", inspectionsExpired + inspectionsExpiring); result.put("parts_low_stock", partsLow); result.put("accidents_open", accidentsOpen); result.put("repairs_in_progress", repairsInProgress); return result;
    }

    private static BigDecimal[] monthlyBucket(Map<String, BigDecimal[]> map, String key, int size) { BigDecimal[] value = map.get(key); if (value == null) { value = new BigDecimal[size]; for (int i = 0; i < size; i++) value[i] = ZERO; map.put(key, value); } return value; }
    private static BigDecimal[] perVehicleBucket(Map<Integer, BigDecimal[]> map, Integer key) { BigDecimal[] value = map.get(key); if (value == null) { value = new BigDecimal[]{ZERO, ZERO, ZERO}; map.put(key, value); } return value; }
}

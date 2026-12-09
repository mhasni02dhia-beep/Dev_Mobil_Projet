package com.rentgo.app.models;

/** Real agency-side transaction; no online payment. */
public class InternalTransaction {
    public int id;
    public int reservation;
    public String reservation_reference;
    public String customer_name;
    public String vehicle_name;
    public String reservation_total;
    public String reservation_start;
    public String reservation_end;
    public String amount;
    public String method;
    public String method_display;
    public String status;
    public String status_display;
    public String note;
    public Integer recorded_by;
    public String recorded_by_name;
    public String created_at;
    public String updated_at;

    public double amountValue() {
        try { return amount == null ? 0 : Double.parseDouble(amount); }
        catch (NumberFormatException e) { return 0; }
    }
}

package com.appds.salesdashboard.model;

import com.google.gson.annotations.SerializedName;

/**
 * One row of SGetSales JSON, e.g.
 * {"QTR":1,"Quantity":25,"Region":"America","Vehicle":"Elise","Year":2016}
 *
 * A plain DTO (Data Transfer Object): simple fields that Gson fills in.
 * @SerializedName maps the service's capitalised JSON keys onto Java-style field names.
 */
public class SaleRecord {

    @SerializedName("Year")     private int year;
    @SerializedName("QTR")      private int qtr;
    @SerializedName("Region")   private String region;
    @SerializedName("Vehicle")  private String vehicle;
    @SerializedName("Quantity") private int quantity;

    // Gson uses the no-argument constructor when it creates objects
    public SaleRecord() {
    }

    public SaleRecord(int year, int qtr, String region, String vehicle, int quantity) {
        this.year = year;
        this.qtr = qtr;
        this.region = region;
        this.vehicle = vehicle;
        this.quantity = quantity;
    }

    // Getters: also used by PropertyValueFactory in the FXML table columns
    public int getYear() { return year; }
    public int getQtr() { return qtr; }
    public String getRegion() { return region; }
    public String getVehicle() { return vehicle; }
    public int getQuantity() { return quantity; }

    // One rule for "is this row usable?", shared by the web source and the cache
    public boolean isValid() {
        return year > 0 && qtr >= 1 && qtr <= 4
                && region != null && !region.isBlank()
                && vehicle != null && !vehicle.isBlank()
                && quantity >= 0;
    }

    @Override
    public String toString() {
        return String.format("%d Q%d %s %s = %d", year, qtr, region, vehicle, quantity);
    }
}

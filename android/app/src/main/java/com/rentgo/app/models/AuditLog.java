package com.rentgo.app.models;

/** Real audit event returned by `GET /api/admin/logs/`. */
public class AuditLog {
    public int id;
    public Integer actor;
    public String actor_name;
    public String action;
    public String target;
    public String ip_address;
    public String created_at;
}

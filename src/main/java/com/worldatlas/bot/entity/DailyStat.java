package com.worldatlas.bot.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "daily_stats")
public class DailyStat {
    @Id
    @Column(name = "day", length = 10)
    private String day;

    @Column(name = "visits", nullable = false)
    private long visits = 0;

    @Column(name = "uniq", nullable = false)
    private long uniq = 0;

    public String getDay() { return day; }
    public void setDay(String d) { this.day = d; }
    public long getVisits() { return visits; }
    public void setVisits(long v) { this.visits = v; }
    public long getUniq() { return uniq; }
    public void setUniq(long u) { this.uniq = u; }
}

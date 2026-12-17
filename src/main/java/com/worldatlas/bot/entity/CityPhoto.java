package com.worldatlas.bot.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "city_photos")
public class CityPhoto {
    @Id
    @Column(name = "city_name", length = 200)
    private String cityName;
    
    @Column(name = "photo_url", length = 500)
    private String photoUrl;
    
    @Column(name = "updated_at")
    private java.time.LocalDateTime updatedAt;
    
    public CityPhoto() {}
    
    public CityPhoto(String cityName, String photoUrl) {
        this.cityName = cityName;
        this.photoUrl = photoUrl;
        this.updatedAt = java.time.LocalDateTime.now();
    }
    
    public String getCityName() { return cityName; }
    public void setCityName(String cityName) { this.cityName = cityName; }
    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
    public java.time.LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(java.time.LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}

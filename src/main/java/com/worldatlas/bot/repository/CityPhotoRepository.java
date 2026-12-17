package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.CityPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CityPhotoRepository extends JpaRepository<CityPhoto, String> {
    void deleteByPhotoUrlContaining(String fragment);
}

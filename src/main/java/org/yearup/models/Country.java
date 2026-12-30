package org.yearup.models;

import jakarta.persistence.*;

import java.math.BigDecimal;

// Reference data: read by the API and never modified by it, so there are no setters.
@Entity
@Table(name = "countries")
public class Country
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "country_id")
    private int countryId;

    @Column(name = "iso_code", nullable = false, length = 2)
    private String isoCode;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "cuisine_name", nullable = false, length = 100)
    private String cuisineName;

    @Column(name = "latitude", nullable = false, precision = 8, scale = 5)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 8, scale = 5)
    private BigDecimal longitude;

    @Column(name = "headline", length = 200)
    private String headline;

    @Column(name = "description")
    private String description;

    // Required by JPA
    public Country()
    {
    }

    public Country(int countryId, String isoCode, String name,
                   String cuisineName, BigDecimal latitude,
                   BigDecimal longitude, String headline,
                   String description)
    {
        this.countryId = countryId;
        this.isoCode = isoCode;
        this.name = name;
        this.cuisineName = cuisineName;
        this.latitude = latitude;
        this.longitude = longitude;
        this.headline = headline;
        this.description = description;
    }

    public int getCountryId()
    {
        return countryId;
    }

    public String getIsoCode()
    {
        return isoCode;
    }

    public String getName()
    {
        return name;
    }

    public String getCuisineName()
    {
        return cuisineName;
    }

    public BigDecimal getLatitude()
    {
        return latitude;
    }

    public BigDecimal getLongitude()
    {
        return longitude;
    }

    public String getHeadline()
    {
        return headline;
    }

    public String getDescription()
    {
        return description;
    }
}

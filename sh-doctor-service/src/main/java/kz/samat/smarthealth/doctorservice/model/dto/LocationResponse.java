package kz.samat.smarthealth.doctorservice.model.dto;

import java.util.List;

/** A country where doctors practise, and its cities that have doctors, sorted by name. */
public record LocationResponse(String country, List<String> cities) {
}

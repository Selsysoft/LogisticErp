package org.ece.blackrose.fleet.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;

/**
 * Belge tipi kümesini virgüllü metin olarak saklar ({@code fleet_settings}). Bilinmeyen kod
 * (enum'dan kaldırılmış tip) okunurken atlanır.
 */
@Converter
public class DocumentTypeSetConverter implements AttributeConverter<Set<DocumentType>, String> {

  @Override
  public String convertToDatabaseColumn(Set<DocumentType> types) {
    if (types == null || types.isEmpty()) {
      return "";
    }
    return EnumSet.copyOf(types).stream().map(Enum::name).collect(Collectors.joining(","));
  }

  @Override
  public Set<DocumentType> convertToEntityAttribute(String column) {
    Set<DocumentType> result = EnumSet.noneOf(DocumentType.class);
    if (column == null || column.isBlank()) {
      return result;
    }
    Arrays.stream(column.split(","))
        .map(String::trim)
        .forEach(
            code ->
                Arrays.stream(DocumentType.values())
                    .filter(type -> type.name().equals(code))
                    .findFirst()
                    .ifPresent(result::add));
    return result;
  }
}

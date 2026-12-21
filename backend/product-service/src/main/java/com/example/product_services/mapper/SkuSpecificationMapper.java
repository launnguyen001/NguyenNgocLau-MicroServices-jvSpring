package com.example.product_services.mapper;

import com.example.product_services.document.SkuSpecificationDocument;
import com.example.product_services.dto.SkuSpecificationDtos;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class SkuSpecificationMapper {

  public SkuSpecificationDocument toDocument(
    UUID skuId,
    SkuSpecificationDtos.UpsertRequest request
  ) {
    SkuSpecificationDocument document = new SkuSpecificationDocument();
    document.setId(skuId.toString());
    document.setAttributes(request.attributes());
    document.setSchemaVersion(
      request.schemaVersion() == null || request.schemaVersion().isBlank()
        ? "1"
        : request.schemaVersion().trim()
    );
    return document;
  }

  public SkuSpecificationDtos.Response toResponse(
    SkuSpecificationDocument document
  ) {
    return new SkuSpecificationDtos.Response(
      UUID.fromString(document.getId()),
      document.getAttributes(),
      document.getSchemaVersion(),
      document.getCreatedAt(),
      document.getUpdatedAt()
    );
  }
}

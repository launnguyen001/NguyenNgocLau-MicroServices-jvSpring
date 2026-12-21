// Run with mongosh against product_service after demo_catalog.sql.
const specs = [];
for (let product = 1; product <= 50; product += 1) {
  for (let variant = 1; variant <= 2; variant += 1) {
    const skuId = `55000000-0000-4000-8000-${String(product * 10 + variant).padStart(12, '0')}`;
    specs.push({
      updateOne: {
        filter: { _id: skuId },
        update: {
          $set: {
            attributes: {
              variant: variant === 1 ? 'Standard' : 'Premium',
              color: variant === 1 ? 'Graphite' : 'Silver',
              material: 'Aluminum and ABS',
              connectivity: 'USB-C',
              powerWatts: 65 + (product % 5) * 15,
              memoryGb: variant === 1 ? 8 : 16,
              storageGb: variant === 1 ? 256 : 512,
              screenInches: 21.5 + (product % 4) * 2,
              weightGrams: 250 + product * 13 + variant * 40,
              warrantyMonths: 12,
              modelNumber: `DEMO-${String(product).padStart(3, '0')}-V${variant}`
            },
            schemaVersion: '1',
            updatedAt: new Date()
          },
          $setOnInsert: { createdAt: new Date() }
        },
        upsert: true
      }
    });
  }
}

db.getSiblingDB('product_service').sku_specifications.bulkWrite(specs, { ordered: true });

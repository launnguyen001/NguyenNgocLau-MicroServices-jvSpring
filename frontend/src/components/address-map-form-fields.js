"use client";

import AddressMapPicker from "@/components/address-map-picker";

export default function AddressMapFormFields({ enabled, values, update }) {
  return (
    <AddressMapPicker
      enabled={enabled}
      initialCoordinates={values}
      onAddressFound={(fields) => {
        Object.entries(fields).forEach(([name, value]) => {
          update(name, value);
        });
      }}
    />
  );
}

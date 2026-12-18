# Band 11 China compatibility

Xiaomi publishes a 212 × 520 AMOLED screen for Band 11. Standard and NFC regulatory identifiers M2616B1 and M2617B1 also appear outside mainland China. The panel size, marketing name, regulatory model and language are insufficient region signals. [Xiaomi display specifications](https://www.mi.com/global/product/xiaomi-smart-band-11/specs/) [Xiaomi hardware model identifiers](https://www.mi.com/tw/product/xiaomi-smart-band-11/specs/)

The app allows watch face management only for the Band 11 device type with a recognised mainland product ID. The exact short or miwear.watch-prefixed codes are q66cn, q66nfc, q66tc, q66u and q66ys. Global firmware entries use q66gl, q66gln, q66glt and q66glu. [Band 11 firmware model table](https://xmfirmwareupdater.com/wearables/xiaomi-smart-band-11/)

Gadgetbridge obtains the model field from the existing authenticated Xiaomi system protocol. A CN band reporting only a regulatory number or a different string will remain unidentified until a discriminating field is confirmed. Test a physical band before extending this allowlist. Installed list, active state, switching and deletion reuse the existing Xiaomi watch face service. Initial authentication continues to use the existing Xiaomi pairing configuration. [Gadgetbridge Xiaomi device support](https://gadgetbridge.org/gadgets/wearables/xiaomi/)

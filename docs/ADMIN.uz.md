# Administrator uchun qo‘llanma

[Русский](ADMIN.md) · Mehmonlar bilan ishlash: [resepshn uchun eslatma](RECEPTION.uz.md) · Server va televizorlar: [texnik uchun, rus tilida](OPERATIONS.md)

Administrator uchta sahifani ko‘radi: «Televizorlar», «Menyu» va «Mehmonxona». Resepshn faqat «Televizorlar»ni ko‘radi. O‘zgarishlar yoqilgan televizorlarga 30 soniya ichida yetib boradi.

Xabarlar, xizmatlar, joylar va tadbirlarni mehmon **siz qanday kiritgan bo‘lsangiz, shunday** ko‘radi. Taom va turkumlarni uch tilda kiritish mumkin, server o‘zi hech narsani tarjima qilmaydi. Yozuvlar qo‘shilgan tartibda turadi, o‘rnini almashtirib bo‘lmaydi.

## Menyu va narxlar

![«Menyu» sahifasi](screenshots/panel/menu-uz.png)

- **Yangi turkum:** «Turkum» → nomi. Nomlar takrorlanmasligi kerak. Faqat bo‘sh turkumni o‘chirish mumkin.
- **Yangi taom:** «Taom qo‘shish» → turkum, nomi, tavsif, narx, rasm. Narx faqat butun son. Rasm PNG yoki JPEG, 5 MB gacha.
- **Tugab qoldi:** taom yonidagi «Mavjud» tugmasini bosing. Televizorda taom mavjud emasligi ko‘rinadi, uni buyurtma qilib bo‘lmaydi. Ikkinchi bosish taomni qaytaradi.
- **O‘zgartirish yoki o‘chirish:** o‘ngdagi qalamcha. Oldingi buyurtmalar o‘zgarmaydi.
- **Tarjimalar:** turkum va taomda RU, UZ va EN maydonlari bor. Ruscha nom majburiy. Tarjima bo‘sh bo‘lsa, mehmon ruscha matnni ko‘radi. Televizor tili boshqa bo‘lsa, inglizchasi chiqadi. Oshxona buyurtmani rus tilida oladi.

Buyurtma summasini server shu sahifadagi narxlar bo‘yicha hisoblaydi. Valyuta butun menyu uchun bitta, u «Mehmonxona» sahifasida beriladi.

## Mehmonxona ma’lumotlari

![«Mehmonxona» → «Asosiy»](screenshots/panel/hotel-uz.png)

| Maydon | Mehmon qayerda ko‘radi |
|---|---|
| Mehmonxona nomi, logotip | Bosh ekran tepasida. Logotip bo‘lmasa, NovaOS belgisi chiqadi |
| Resepshn raqami | Bosh ekran pastida va maslahatlarda |
| Fon | Kechki manzara o‘rniga rasm. PNG yoki JPEG, 5 MB gacha |
| Kenglik va uzunlik | Ob-havo shular bo‘yicha aniqlanadi. «Shahar» maydoni ob-havoga ta’sir qilmaydi |
| Ekran saqlagich, daqiqa | Necha daqiqa tugma bosilmasa, soat chiqadi. Kanal ko‘rilayotganda ekran saqlagich chiqmaydi |
| Buyurtmalar boshlanishi / tugashi | Oshxona vaqti «Xonaga xizmat» tepasida. Boshqa vaqtda menyu ko‘rinadi, lekin buyurtma berib bo‘lmaydi. Yarim tundan o‘tishi mumkin: 18:00 dan 02:00 gacha. Bir xil vaqt kechayu kunduz degani, boshida shunday turadi |
| Tun boshlanishi / tugashi | Shu vaqtda ekran saqlagich qorong‘i bo‘ladi |

**Wi‑Fi.** Tarmoq va parol televizorning bosh ekranida QR-kod bilan birga ko‘rinadi. **Faqat mehmonlar tarmog‘ini** kiriting, xizmat tarmog‘ini emas. Routerda parol o‘zgarsa, bu yerda ham o‘zgartiring: panel routerni boshqarmaydi.

O‘zgartirgandan keyin bo‘lim pastidagi «Saqlash» tugmasini bosing.

## «Bugun mehmonxonada», spa va shahar

![Mehmon uchun bo‘limlar](screenshots/panel/content-uz.png)

- **Bugun mehmonxonada:** nomi, vaqti, joyi. Ekranga uchta karta sig‘adi, qolganlarini mehmon varaqlaydi. Bo‘sh bo‘lim ko‘rinmaydi. O‘tib ketgan tadbirlar o‘zi yo‘qolmaydi.
- **Spa va xizmatlar:** nomi, ish vaqti, narxi, rasmi. Televizordan yozilib bo‘lmaydi, mehmon resepshn raqamini ko‘radi.
- **Shahar:** joy, tavsif, masofa va xarita havolasi. Havola telefon uchun QR-kodga aylanadi.

## Kanallar pleylisti

M3U havolasini «M3U pleylisti» maydoniga qo‘ying. Havola **televizordan** ochilishi kerak: televizor kanallarni server orqali emas, o‘zi yuklaydi.

- «XMLTV dasturi» majburiy emas. Maydon bo‘sh bo‘lsa, dastur pleylistning o‘zidan olinadi, agar u yerda ko‘rsatilgan bo‘lsa.
- Pleylist bo‘lmasa, «TV kanallar» tugmasi televizorning o‘z TV ilovasini ochadi. Tyuner bo‘lmasa, mehmon kanallar hali sozlanmaganini ko‘radi.

Emulyatorda tekshirilgan. Haqiqiy televizorda ovoz, silliqlik va 1080p oqimi tekshirilmagan.

## Xodimlar loginlari

«Mehmonxona» → «Xodimlar» → «Qo‘shish».

- Login: lotin harflari, raqamlar, nuqta, chiziqcha, pastki chiziq. Parol kamida 12 belgi.
- Har bir xodimga alohida login oching. Xodim ishdan ketsa, loginni o‘chiring: kirish darhol yopiladi.
- Login o‘zgartirilgandan keyin xodim qayta kiradi.
- O‘z loginingizni o‘chirib yoki resepshnga aylantirib bo‘lmaydi.

**Ikkita administrator bo‘lsin.** Parolni pochta orqali tiklash yo‘q. Unutilgan parolni faqat boshqa administrator almashtira oladi.

## Televizorni ulash va uzish

![«Mehmonxona» → «TV ulash»](screenshots/panel/pair-uz.png)

**Ulash:** televizorda kod olish tugmasini bosing. Panelda xonani tanlang, olti raqamni kiriting va «Ulash»ni bosing. Kod 10 daqiqa amal qiladi. Bitta xonada ko‘pi bilan ikkita televizor bo‘ladi.

**Yangi xona:** «Xona» → harflar, raqamlar va chiziqcha. Saqlashdan oldin tekshiring: panelda xona nomini o‘zgartirib yoki xonani o‘chirib bo‘lmaydi.

**Uzish:** xonani oching → «Uzish».

1. Avval chiqishni rasmiylashtiring va «Tozalandi» yozuvini kuting. **Uzishning o‘zi hech narsani o‘chirmaydi.**
2. Televizor yoqilgan bo‘lishi kerak. Bir daqiqa ichida unda ulash ekrani chiqadi.
3. Shundan keyin televizor sozlamalarida zavod holatiga qaytarish yana ochiladi. Televizor ulangan va Device Owner yoqilgan paytda bu amal mehmon uchun yopiq.

Dasturni yangi televizorga o‘rnatish [texnik qo‘llanmasida](OPERATIONS.md#новый-телевизор), rus tilida.

## «Hisoblarni o‘chirmaslik»

Mehmon chiqqandan keyin televizor barcha hisoblarni o‘chiradi. Televizorlarda mehmonxonaning o‘z hisobi bo‘lsa, uning manzilini shu maydonga yozing: har qatorga bittadan, televizordagidek aniq.

- Manzilda xato bo‘lsa, hisob o‘chib ketadi. Mehmon manzilini bu yerga yozmang: u keyingi mehmonga qolib ketadi.
- Mehmon bu hisobni televizorda ocha oladi. Shaxsiy yoki pochta va to‘lov ulangan ish hisobidan foydalanmang.
- Ilovalar ma’lumotlari baribir o‘chadi, shuning uchun YouTube’da hisobni qayta tanlash kerak bo‘lishi mumkin.

Haqiqiy Google hisobi bilan tekshirilmagan: avval [televizorda tekshirish](TV-CHECK.md) ro‘yxatidagi 19-qadamni bajaring (rus tilida).

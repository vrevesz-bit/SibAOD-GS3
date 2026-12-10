# SibAOD GS3

Önálló, tiszta fekete (`#000000`) AMOLED hátterű lezárt képernyős és AOD vércukor-kijelző alkalmazás **Sibionics GS3** szenzorhoz Androidra (külső alkalmazások, például xDrip+ nélkül működik).

## Főbb funkciók
* **Független háttérszinkronizálás:** `AlarmManager` és `WakeLock` alapú 1 perces közvetlen lekérdezés a Sibionics Follow (Megosztás) szerverről.
* **Teljesen fekete lezárt képernyős nézet:** Képernyő lezárásakor automatikusan megjeleníti az aktuális vércukorértéket és trendnyilat tiszta fekete hátteren, valamint fekete értesítési kártyán.
* **Színkódolt értékek és trendvonal:**
  * **4,0 mmol/L alatt:** Vörös
  * **4,0 – 9,9 mmol/L között:** Zöld
  * **10,0 – 11,9 mmol/L között:** Sárga
  * **12,0 mmol/L és felette:** Piros
* **Szabadon állítható pozíció élő előnézettel:** A bal felső saroktól `(0, 0)` indulva két csúszkával (X és Y) pixelpontosan eltolható a kijelzőn megjelenő érték helye.
* **Mezőzárolás aktív kapcsolatnál:** Sikeres csatlakozás után az e-mail és jelszó mezők zárolódnak a véletlen átírás ellen; leállításkor vagy hiba esetén újra szerkeszthetők.

## Telepítés és beállítás
1. Töltsd le a legfrissebb `.apk` fájlt a jobb oldali **Releases** menüpontból (`SibAOD-GS3-v1.0.0.apk`), és telepítsd a telefonodra.
2. Az első indításkor engedélyezd az **Értesítéseket**, az **Akkumulátor-korlátozás alóli kivételt** (*Nem korlátozott*), valamint a **Megjelenítés más alkalmazások felett** jogosultságot.
3. Add meg a Sibionics Follow (Megosztás) fiókod e-mail címét és jelszavát, majd nyomj az **INDÍTÁS** gombra.
4. A két pozíció-csúszkával állítsd be a kívánt helyet a fekete előnézeti keretben, majd ellenőrizd a **TELJES KÉPERNYŐS ELŐNÉZET MEGNYITÁSA** gombbal.

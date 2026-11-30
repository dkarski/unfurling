# language: pl
# Wspólne scenariusze wymiany (kontrakt: EXCHANGE.md, wersja 1). Obie aplikacje piszą do nich własne kroki.
# „Nadawca” pokazuje kod albo zapisuje plik, „odbiorca” skanuje kod albo wczytuje plik (te same reguły). Czasy porównujemy według zegarów urządzeń.

Funkcja: Wymiana dziennika przez kody QR i plik

  Zasada: Odczyt jest automatyczny, import zawsze świadomy, jedno potwierdzenie całej paczki

    Scenariusz: U1 Pierwsza wymiana do pustego urządzenia
      Zakładając, że Kompakt ma nawyki „Rest”, „Stretch” i „Water”
      I web nie ma żadnych nawyków
      Gdy web odczyta dane z Kompakta
      Wtedy web pyta „Wczytać dziennik?”
      Gdy wybiorę „Wczytaj”
      Wtedy web ma nawyki „Rest”, „Stretch” i „Water” w tej samej kolejności, z tymi samymi wykonanymi dniami

    Scenariusz: U2 Nowsze dane, tutaj bez zmian
      Zakładając, że po ostatniej wymianie zaznaczyłem dzisiejszy dzień „Water” na Kompakcie
      I w webie od ostatniej wymiany niczego nie zmieniałem
      Gdy web odczyta dane z Kompakta
      Wtedy web pyta „Zastąpić dziennik?”, mówi, że odebrany dziennik jest nowszy, i wyróżnia „Zastąp”

    Scenariusz: U3 Starsze dane
      Zakładając, że po ostatniej wymianie zaznaczyłem dzisiejszy dzień „Water” na Kompakcie
      Gdy Kompakt odczyta dane z webu
      Wtedy Kompakt mówi, że odebrany dziennik jest starszy, i wyróżnia „Anuluj”

    Scenariusz: U4 Zmiany na obu urządzeniach
      Zakładając, że po ostatniej wymianie zaznaczyłem „Water” na Kompakcie w poniedziałek
      I zaznaczyłem „Walk” w webie we wtorek
      Gdy Kompakt odczyta dane z webu
      Wtedy Kompakt nie mówi, że dane są nowsze, tylko że tutaj są zmiany, których może nie być w odebranym dzienniku
      I wyróżnia „Anuluj”
      Gdy wybiorę „Zastąp”
      Wtedy Kompakt ma dziennik z webu, a poniedziałkową „Water” przywraca „Cofnij wczytanie”

    Scenariusz: U5 Te same dane
      Zakładając, że od ostatniej wymiany nie zmieniałem nawyków ani wyglądu na żadnym urządzeniu
      Gdy web odczyta dane z Kompakta
      Wtedy web informuje „Masz już te dane.” bez pytania i bez kopii

    Scenariusz: U15 Anulowanie
      Zakładając, że web pyta „Zastąpić dziennik?”
      Gdy wybiorę „Anuluj”
      Wtedy dziennik w webie się nie zmienia

    Scenariusz: U13 Usunięty nawyk znika po zastąpieniu
      Zakładając, że trwale usunąłem nawyk „Walk” na Kompakcie po ostatniej wymianie
      Gdy web odczyta dane z Kompakta i wybiorę „Zastąp”
      Wtedy web nie ma nawyku „Walk”

    Scenariusz: Wczytany stan nie udaje lokalnych zmian
      Zakładając, że web wczytał dziennik z Kompakta i niczego w webie nie zmieniałem
      I potem zaznaczyłem dzień na Kompakcie
      Gdy web odczyta dane z Kompakta
      Wtedy web mówi, że odebrany dziennik jest nowszy

  Zasada: Wygląd jedzie zawsze i jest częścią tego samego potwierdzenia

    Scenariusz: U6 Inny wygląd
      Zakładając, że na Kompakcie wybrałem znak „Dot”, a w webie jest „Fill”
      Gdy web odczyta dane z Kompakta
      Wtedy pytanie mówi „Zastąpi nawyki, wpisy i wygląd dziennika.”
      Gdy wybiorę „Zastąp”
      Wtedy web używa znaku „Dot”
      I motyw i język w webie się nie zmieniają

    Scenariusz: U7 Ten sam wygląd
      Zakładając, że wygląd jest taki sam na obu urządzeniach
      Gdy web odczyta nowsze dane z Kompakta
      Wtedy pytanie mówi „Zastąpi nawyki i wpisy.”

  Zasada: Ostatnie wczytanie można cofnąć

    Scenariusz: H1 Cofnięcie wczytania
      Zakładając, że web ma nawyki i odczyta inne dane z pliku
      Gdy wybiorę „Zastąp”
      Wtedy w sekcji „Ostatnie wczytanie” jest „Z pliku” z datą i godziną
      Gdy wybiorę „Cofnij wczytanie” i potwierdzę
      Wtedy web ma dziennik sprzed wczytania
      I sekcji „Ostatnie wczytanie” nie ma

    Scenariusz: H2 Bez kopii nie ma zastąpienia
      Zakładając, że nie da się zapisać kopii (brak miejsca)
      Gdy wybiorę „Zastąp”
      Wtedy dziennik się nie zmienia i widzę „Nie udało się wczytać. Dziennik się nie zmienił.”

    Scenariusz: H3 Jedna kopia
      Zakładając, że wczytałem dane dwa razy
      Gdy cofnę wczytanie
      Wtedy web ma dziennik sprzed drugiego wczytania

    Scenariusz: H5 Zmiany po wczytaniu
      Zakładając, że po wczytaniu zaznaczyłem dzień
      Gdy wybiorę „Cofnij wczytanie”
      Wtedy pytanie mówi „Zmiany wprowadzone po wczytaniu zostaną usunięte.” i wyróżnia „Anuluj”

    Scenariusz: H4 Kopia nie jedzie w paczce
      Zakładając, że web ma kopię ostatniego wczytania
      Gdy Kompakt wczyta dane z webu
      Wtedy Kompakt nie dostaje tej kopii

  Zasada: Paczka może mieć kilka kodów

    Scenariusz: U8 Kody w dowolnej kolejności
      Zakładając, że web pokazuje paczkę „large” z 2 kodów w pętli
      Gdy Kompakt odczyta najpierw drugi, potem pierwszy kod
      Wtedy Kompakt pokazuje „Odczytano 1 z 2”, a potem pyta o nawyki
      I ma 30 nawyków z paczki „large”

    Scenariusz: U9 Przerwana wymiana
      Zakładając, że Kompakt odczytał 2 z 5 kodów
      Gdy zamknę ekran wymiany
      Wtedy nawyki na Kompakcie się nie zmieniają

    Scenariusz: U10 Kody różnych paczek się nie mieszają
      Zakładając, że web odczytał pierwszy kod jednej paczki
      Gdy odczyta kod innej paczki
      Wtedy postęp pierwszej paczki się nie zmienia

  Zasada: Kody, których nie można wczytać, niczego nie zmieniają

    Scenariusz: U10 Obcy kod
      Gdy web odczyta kod QR, który nie jest kodem Unfurling
      Wtedy web informuje „To nie jest kod Unfurling”

    Scenariusz: U11 Nowsza wersja formatu
      Gdy Kompakt odczyta kod w nowszej wersji formatu
      Wtedy Kompakt informuje „Ten kod jest z nowszej wersji Unfurling. Zaktualizuj aplikację.”

    Scenariusz: U14 Pusty nadawca
      Zakładając, że Kompakt nie ma żadnych nawyków
      Gdy wybiorę wysłanie nawyków
      Wtedy Kompakt informuje „Nie ma czego wysłać.” i nie pokazuje kodu

  Zasada: Podejrzany zegar jest sygnalizowany

    Scenariusz: U12 Zegar nadawcy się spieszy
      Zakładając, że zegar Kompakta wyprzedza zegar komputera o 3 godziny
      Gdy web odczyta dane z Kompakta
      Wtedy web nie mówi, że dane są nowsze, a pod pytaniem jest dopisek o zegarze

  Reguła: Odbiorca wybiera całe kolekcje, bez zmiany formatu v1
    Scenariusz: Wczytanie samego wyglądu zachowuje nawyki i wpisy
      Zakładając, że odbiorca wybiera tylko wygląd dziennika
      Kiedy potwierdza wczytanie
      Wtedy nawyki, wszystkie wpisy i zegar nawyków pozostają bez zmian
      Oraz język i motyw pozostają lokalne

    Scenariusz: Cofnięcie zachowuje późniejsze zmiany poza zakresem importu
      Zakładając, że ostatni import obejmował tylko nawyki i wpisy
      Oraz po imporcie zmieniono wygląd
      Kiedy odbiorca cofa import
      Wtedy przywrócone są tylko nawyki i wpisy
      Oraz wygląd i jego zegar pozostają bez zmian

    Scenariusz: Identyczny wybrany zakres zachowuje wcześniejszą kopię
      Zakładając, że zaznaczone dane są już na urządzeniu
      Kiedy odbiorca próbuje je wczytać
      Wtedy nic nie jest zapisywane
      Oraz wcześniejsze cofnięcie pozostaje dostępne

    Scenariusz: Nieaktualna odpowiedź nie zastępuje późniejszych zmian
      Zakładając, że pokazano pytanie o import lub cofnięcie
      Oraz dane lub kopia cofnięcia zmieniły się po pokazaniu pytania
      Kiedy odbiorca potwierdza operację
      Wtedy zapis jest odrzucony bez zmiany danych i kopii

package com.diseasemod;

public enum Disease {
    BLINDNESS("blindness", "Blindness", "Слепота", "You can barely see anything."),
    MUTENESS("muteness", "Muteness", "Немота", "You cannot speak in chat."),
    NO_LEFT_HAND("no_left_hand", "No Left Hand", "Без левой руки", "You cannot hold anything in your off-hand."),
    ASTHMA("asthma", "Asthma", "Астма", "Sprinting too long triggers an attack: darkness and breathlessness."),
    DIABETES("diabetes", "Diabetes", "Диабет", "Blood sugar drifts in waves, rises from food or stress, and drops when sprinting."),
    FEVER("fever", "Fever", "Лихорадка", "Periodic chills; extreme heat worsens them, cool water eases them."),
    OCD("ocd", "OCD", "ОКР", "Obsessive tasks: fail to complete in time and you die."),
    NIGHT_BLINDNESS("night_blindness", "Night Blindness", "Куриная слепота", "In low light, you can barely see."),
    INSOMNIA("insomnia", "Insomnia", "Бессонница", "You cannot sleep in a bed."),
    ACROPHOBIA("acrophobia", "Acrophobia", "Акрофобия", "Near steep drops, panic sets in and vision darkens."),
    TREMOR("tremor", "Tremor", "Тремор", "Your hands shake and your aim trembles."),
    CEREBRAL_PALSY("cerebral_palsy", "Cerebral Palsy", "ДЦП", "Twitching, unsteady gait, and sudden involuntary spasms."),
    LIMP("limp", "Limp", "Хромота", "You barely walk; movement speed is noticeably reduced."),
    SCHIZOPHRENIA("schizophrenia", "Schizophrenia", "Шизофрения", "You hear phantom mob and ambient sounds that aren't real."),
    EPILEPSY("epilepsy", "Epilepsy", "Эпилепсия", "Sudden seizures shake your view and freeze movement."),
    NARCOLEPSY("narcolepsy", "Narcolepsy", "Нарколепсия", "You randomly fall asleep in the middle of the day."),
    VERTIGO("vertigo", "Vertigo", "Головокружение", "The world spins and sways before your eyes."),
    DEAFNESS("deafness", "Deafness", "Глухота", "You can barely hear any game sounds."),
    HEMOPHILIA("hemophilia", "Hemophilia", "Гемофилия", "Physical trauma opens bleeding unless bandaged."),
    ANEMIA("anemia", "Anemia", "Анемия", "Low blood count: reduced max health and dizziness on exertion."),
    ALLERGY("allergy", "Flower Allergy", "Аллергия на цветы", "Flowers nearby make your eyes water and blur."),
    AQUAPHOBIA("aquaphobia", "Aquaphobia", "Аквафобия", "Water and open rain trigger overwhelming panic."),
    CLAUSTROPHOBIA("claustrophobia", "Claustrophobia", "Клаустрофобия", "Tight enclosed spaces trigger panic and darkness."),
    HICCUPS("hiccups", "Hiccups", "Икота", "You hiccup periodically, jolting your camera."),
    STUTTER("stutter", "Stutter", "Заикание", "Your chat messages stutter and repeat first letters."),
    ALEXIA("alexia", "Alexia", "Алексия", "You cannot read: letters scramble into random characters."),
    DYSLEXIA("dyslexia", "Dyslexia", "Дислексия", "About a third of letters in text get jumbled up."),
    OSTEOPOROSIS("osteoporosis", "Osteoporosis", "Остеопороз", "Fragile bones: all fall damage is doubled."),
    PARANOIA("paranoia", "Paranoia", "Паранойя", "Hallucinations: fake join alerts and eerie sounds nearby."),
    TUNNEL_VISION("tunnel_vision", "Tunnel Vision", "Туннельное зрение", "Screen edges darken: you only see a narrow center."),
    DWARFISM("dwarfism", "Dwarfism", "Карликовость", "Your height is reduced by a quarter."),
    GIGANTISM("gigantism", "Gigantism", "Гигантизм", "You are 30 percent taller and cannot fit through 2-block doors."),
    HELIOPHOBIA("heliophobia", "Heliophobia", "Гелиофобия", "Bright open sunlight triggers panic attacks."),
    WEAK_HANDS("weak_hands", "Weak Hands", "Слабые руки", "Held items can slip out of your main hand."),
    BEE_DISRESPECT("bee_disrespect", "Bee Disrespect", "Неуважение к пчёлам", "Any bee with line of sight attacks you unprovoked."),
    SHORT_ARMS("short_arms", "Short Arms", "Короткие руки", "Mining reach reduced by 2 blocks, attack reach by 1.5 blocks."),
    MUSCLE_WEAKNESS("muscle_weakness", "Muscle Weakness", "Мышечная слабость", "Mining speed is halved, though combat damage stays normal."),
    HEART_DISEASE("heart_disease", "Heart Disease", "Порок сердца", "Maximum health is reduced to 7 hearts."),
    AMNESIA("amnesia", "Amnesia", "Амнезия", "Lost sense of direction: F3 coords, compasses, maps, and locator fail.");

    public final String id;
    public final String title;
    public final String titleRu;
    public final String description;

    Disease(String id, String title, String titleRu, String description) {
        this.id = id;
        this.title = title;
        this.titleRu = titleRu;
        this.description = description;
    }

    public String titleKey() {
        return "disease.diseases." + id;
    }

    public String descriptionKey() {
        return "disease.diseases." + id + ".desc";
    }

    public String detailKey() {
        return "disease.diseases." + id + ".detail";
    }

    public boolean isPhobia() {
        return this == ACROPHOBIA || this == AQUAPHOBIA
                || this == CLAUSTROPHOBIA || this == HELIOPHOBIA;
    }

    public static Disease byId(String id) {
        for (Disease d : values()) {
            if (d.id.equals(id)) {
                return d;
            }
        }
        return null;
    }
}

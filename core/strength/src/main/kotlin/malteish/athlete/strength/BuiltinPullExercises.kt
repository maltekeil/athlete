package malteish.athlete.strength

import malteish.athlete.plan.MeasurementProfile.BODYWEIGHT_REPS
import malteish.athlete.plan.MeasurementProfile.BODYWEIGHT_TIME
import malteish.athlete.plan.MeasurementProfile.REPS
import malteish.athlete.plan.MeasurementProfile.WEIGHT_REPS
import malteish.athlete.strength.ExerciseCategory.SKILL
import malteish.athlete.strength.LoadConvention.PER_SIDE
import malteish.athlete.strength.LoadConvention.TOTAL
import malteish.athlete.strength.Muscle.ABS
import malteish.athlete.strength.Muscle.BICEPS
import malteish.athlete.strength.Muscle.FOREARMS
import malteish.athlete.strength.Muscle.FRONT_DELTS
import malteish.athlete.strength.Muscle.HIP_FLEXORS
import malteish.athlete.strength.Muscle.LATS
import malteish.athlete.strength.Muscle.LOWER_BACK
import malteish.athlete.strength.Muscle.OBLIQUES
import malteish.athlete.strength.Muscle.REAR_DELTS
import malteish.athlete.strength.Muscle.SIDE_DELTS
import malteish.athlete.strength.Muscle.TRICEPS
import malteish.athlete.strength.Muscle.UPPER_BACK

/** Pulling exercises for back and biceps. */
internal val pullExercises: List<Exercise> = listOf(
    builtin(
        "pull-up", "Pull-up", "Klimmzug", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Hang from the bar with an overhand grip. Pull until the chin is above the bar and lower yourself until the arms are straight. Added load goes in the load field; a negative load means assistance, e.g. a band.",
        "Im Obergriff an der Stange hängen. Hochziehen, bis das Kinn über der Stange ist, und bis zur Armstreckung absenken. Zusatzgewicht wird als Last eingetragen; eine negative Last bedeutet Unterstützung, z. B. durch ein Band.",
    ),
    builtin(
        "chin-up", "Chin-up", "Klimmzug im Untergriff", BODYWEIGHT_REPS, TOTAL, listOf(LATS, BICEPS), listOf(UPPER_BACK, FOREARMS), "pull-up bar",
        "Like the pull-up, with palms facing you and hands about shoulder width apart.",
        "Wie der Klimmzug, mit den Handflächen zu dir und etwa schulterbreitem Griff.",
        variantOf = "pull-up",
    ),
    builtin(
        "neutral-grip-pull-up", "Neutral-grip pull-up", "Klimmzug im Neutralgriff", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Pull-up with the palms facing each other.",
        "Klimmzug mit zueinander gerichteten Handflächen.",
        variantOf = "pull-up",
    ),
    builtin(
        "wide-grip-pull-up", "Wide-grip pull-up", "Klimmzug breit", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Pull-up with the hands clearly wider than the shoulders.",
        "Klimmzug mit deutlich mehr als schulterbreitem Griff.",
        variantOf = "pull-up",
    ),
    builtin(
        "band-assisted-pull-up", "Band-assisted pull-up", "Klimmzug mit Band", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "band",
        "Pull-up with a band that takes part of the weight. Enter the support as a negative load if you know it.",
        "Klimmzug mit einem Band, das einen Teil des Gewichts trägt. Die Hilfe als negative Last eintragen, falls bekannt.",
        variantOf = "pull-up",
    ),
    builtin(
        "ring-pull-up", "Ring pull-up", "Klimmzug an Ringen", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "rings",
        "Pull-up on rings. The hands may turn freely on the way up.",
        "Klimmzug an Ringen. Die Hände dürfen sich beim Ziehen frei drehen.",
        variantOf = "pull-up",
    ),
    builtin(
        "false-grip-pull-up", "False grip pull-up", "Klimmzug im False Grip", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "rings",
        "Pull-up with the wrists on top of the bar or rings, as needed for a muscle-up.",
        "Klimmzug mit den Handgelenken über Stange oder Ringen, wie man es für den Muscle-up braucht.",
        variantOf = "pull-up",
    ),
    builtin(
        "archer-pull-up", "Archer pull-up", "Klimmzug Archer", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Wide grip. Pull towards one hand while the other arm stays nearly straight, then change sides.",
        "Breiter Griff. Zu einer Hand ziehen, der andere Arm bleibt fast gestreckt, dann die Seite wechseln.",
        variantOf = "pull-up",
    ),
    builtin(
        "typewriter-pull-up", "Typewriter pull-up", "Klimmzug Typewriter", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Pull up and move from one hand to the other with the chin above the bar.",
        "Hochziehen und mit dem Kinn über der Stange von einer Hand zur anderen wandern.",
        variantOf = "pull-up",
        category = SKILL,
    ),
    builtin(
        "commando-pull-up", "Commando pull-up", "Klimmzug Commando", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(BICEPS, FOREARMS, UPPER_BACK, OBLIQUES), "pull-up bar",
        "Stand along the bar and grip it with the hands one behind the other. Pull up with the head alternately left and right of the bar.",
        "Längs zur Stange, die Hände greifen hintereinander. Hochziehen, der Kopf geht abwechselnd links und rechts an der Stange vorbei.",
        variantOf = "pull-up",
    ),
    builtin(
        "l-sit-pull-up", "L-sit pull-up", "Klimmzug im L-Sitz", BODYWEIGHT_REPS, TOTAL, listOf(LATS, ABS), listOf(HIP_FLEXORS, UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Pull-up with the legs held out horizontally in front.",
        "Klimmzug mit waagerecht nach vorne gestreckten Beinen.",
        variantOf = "pull-up",
    ),
    builtin(
        "high-pull-up", "High pull-up", "Hoher Klimmzug", BODYWEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(BICEPS, FOREARMS), "pull-up bar",
        "Pull explosively until the chest or belly reaches the bar.",
        "Kraftvoll ziehen, bis Brust oder Bauch die Stange erreichen.",
        variantOf = "pull-up",
    ),
    builtin(
        "scapular-pull-up", "Scapular pull-up", "Schulterblatt-Klimmzug", BODYWEIGHT_REPS, TOTAL, listOf(UPPER_BACK, LATS), listOf(FOREARMS), "pull-up bar",
        "Hang with straight arms and pull only the shoulder blades down and together.",
        "Mit gestreckten Armen hängen und nur die Schulterblätter nach unten und zusammen ziehen.",
        variantOf = "pull-up",
    ),
    builtin(
        "ice-cream-maker", "Ice cream maker", "Ice Cream Maker", BODYWEIGHT_REPS, TOTAL, listOf(LATS, ABS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "From the top of a pull-up, push away until the body is horizontal with straight arms, then pull back up.",
        "Aus der oberen Klimmzugposition wegdrücken, bis der Körper mit gestreckten Armen waagerecht ist, und wieder hochziehen.",
        variantOf = "pull-up",
        category = SKILL,
    ),
    builtin(
        "machine-assisted-pull-up", "Machine-assisted pull-up", "Klimmzug am Gerät mit Unterstützung", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "machine",
        "Pull-up on a machine that carries part of the weight. Enter the support as a negative load.",
        "Klimmzug an einem Gerät, das einen Teil des Gewichts trägt. Die Hilfe als negative Last eintragen.",
        variantOf = "pull-up",
    ),
    builtin(
        "negative-pull-up", "Negative pull-up", "Negativer Klimmzug", BODYWEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS, FOREARMS), "pull-up bar",
        "Start with the chin above the bar and lower yourself as slowly as possible.",
        "Mit dem Kinn über der Stange beginnen und so langsam wie möglich ablassen.",
        variantOf = "pull-up",
    ),
    builtin(
        "one-arm-pull-up", "One-arm pull-up", "Einarmiger Klimmzug", BODYWEIGHT_REPS, TOTAL, listOf(LATS, BICEPS), listOf(UPPER_BACK, FOREARMS, OBLIQUES), "pull-up bar",
        "Pull up with one arm, the other hand does not help.",
        "Mit einem Arm hochziehen, die andere Hand hilft nicht.",
        variantOf = "pull-up",
        category = SKILL,
    ),
    builtin(
        "lat-pulldown", "Lat pulldown", "Latzug", WEIGHT_REPS, TOTAL, listOf(LATS), listOf(UPPER_BACK, BICEPS), "cable machine",
        "Sit with the thighs fixed under the pad. Pull the bar down to the upper chest and let it rise until the arms are straight. The load is what the stack shows.",
        "Sitzen, die Oberschenkel unter dem Polster fixiert. Die Stange zur oberen Brust ziehen und zurückführen, bis die Arme gestreckt sind. Die Last ist die Angabe am Gewichtsblock.",
    ),
    builtin(
        "close-grip-lat-pulldown", "Close-grip lat pulldown", "Latzug eng", WEIGHT_REPS, TOTAL, listOf(LATS), listOf(BICEPS, UPPER_BACK), "cable",
        "Lat pulldown with a narrow handle. Pull it to the upper chest and return slowly.",
        "Latzug mit engem Griff. Zur oberen Brust ziehen und langsam zurücklassen.",
        variantOf = "lat-pulldown",
    ),
    builtin(
        "underhand-lat-pulldown", "Underhand lat pulldown", "Latzug im Untergriff", WEIGHT_REPS, TOTAL, listOf(LATS, BICEPS), listOf(UPPER_BACK), "cable",
        "Lat pulldown with the palms facing you. Pull the bar to the upper chest.",
        "Latzug mit den Handflächen zu sich. Die Stange zur oberen Brust ziehen.",
        variantOf = "lat-pulldown",
    ),
    builtin(
        "one-arm-lat-pulldown", "One-arm lat pulldown", "Latzug einarmig", WEIGHT_REPS, TOTAL, listOf(LATS), listOf(BICEPS, UPPER_BACK, OBLIQUES), "cable",
        "Lat pulldown with one arm at a time. The load is what one arm moves.",
        "Latzug mit einem Arm nach dem anderen. Die Last ist die eines Arms.",
        variantOf = "lat-pulldown",
    ),
    builtin(
        "straight-arm-pulldown", "Straight-arm pulldown", "Latzug mit gestreckten Armen", WEIGHT_REPS, TOTAL, listOf(LATS), listOf(TRICEPS, ABS), "cable",
        "Pull the bar down to the thighs with straight arms and return slowly.",
        "Die Stange mit gestreckten Armen bis zu den Oberschenkeln ziehen und langsam zurücklassen.",
        variantOf = "lat-pulldown",
    ),
    builtin(
        "dead-hang", "Dead hang", "Passives Hängen", BODYWEIGHT_TIME, TOTAL, listOf(FOREARMS), listOf(LATS), "pull-up bar",
        "Hang from a bar with straight arms and relaxed shoulders. The time is how long you hold on.",
        "Mit gestreckten Armen und lockeren Schultern an einer Stange hängen. Die Zeit ist, wie lange du dich hältst.",
    ),
    builtin(
        "active-hang", "Active hang", "Aktives Hängen", BODYWEIGHT_TIME, TOTAL, listOf(LATS, UPPER_BACK), listOf(FOREARMS), "pull-up bar",
        "Hang from the bar with the shoulder blades pulled down and the body under tension.",
        "An der Stange hängen, die Schulterblätter nach unten gezogen, der Körper unter Spannung.",
        variantOf = "dead-hang",
    ),
    builtin(
        "one-arm-hang", "One-arm hang", "Einarmiges Hängen", BODYWEIGHT_TIME, TOTAL, listOf(FOREARMS), listOf(LATS, OBLIQUES), "pull-up bar",
        "Hang from the bar with one hand. The time is that of one side.",
        "Mit einer Hand an der Stange hängen. Die Zeit gilt für eine Seite.",
        variantOf = "dead-hang",
    ),
    builtin(
        "barbell-row", "Barbell row", "Langhantelrudern", WEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, LOWER_BACK, FOREARMS), "barbell",
        "Hinge forward with a long back, bar hanging below the shoulders. Pull it to the lower ribs, elbows close to the body, and lower it under control.",
        "Mit langem Rücken nach vorne beugen, die Stange hängt unter den Schultern. Zu den unteren Rippen ziehen, Ellbogen nah am Körper, und kontrolliert absenken.",
    ),
    builtin(
        "one-arm-dumbbell-row", "One-arm dumbbell row", "Einarmiges Kurzhantelrudern", WEIGHT_REPS, PER_SIDE, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, FOREARMS), "dumbbell, bench",
        "One hand and knee on a bench, the other hand holds the dumbbell. Pull it towards the hip and lower it again. Count repetitions per side.",
        "Eine Hand und ein Knie auf der Bank, die andere Hand hält die Kurzhantel. Zur Hüfte ziehen und wieder senken. Wiederholungen je Seite zählen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "dumbbell-row", "Two-arm dumbbell row", "Kurzhantelrudern beidarmig", WEIGHT_REPS, PER_SIDE, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, LOWER_BACK, FOREARMS), "dumbbells",
        "Bent over, a dumbbell in each hand. Pull both towards the hips and lower them slowly.",
        "Vorgebeugt, in jeder Hand eine Kurzhantel. Beide zur Hüfte ziehen und langsam senken.",
        variantOf = "barbell-row",
    ),
    builtin(
        "kettlebell-row", "Kettlebell row", "Kettlebell-Rudern", WEIGHT_REPS, PER_SIDE, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, LOWER_BACK, FOREARMS), "kettlebells",
        "Bent over, pull the kettlebell towards the hip and lower it slowly.",
        "Vorgebeugt die Kettlebell zur Hüfte ziehen und langsam senken.",
        variantOf = "barbell-row",
    ),
    builtin(
        "chest-supported-row", "Chest-supported row", "Rudern auf der Schrägbank liegend", WEIGHT_REPS, TOTAL, listOf(UPPER_BACK, LATS), listOf(REAR_DELTS, BICEPS), "bench",
        "Lie face down on an incline bench. Pull the weight towards the body and lower it slowly.",
        "Bäuchlings auf der Schrägbank liegen. Das Gewicht zum Körper ziehen und langsam senken.",
        variantOf = "barbell-row",
    ),
    builtin(
        "machine-row", "Machine row", "Rudern am Gerät", WEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, FOREARMS), "machine",
        "Chest against the pad. Pull the handles towards the body and return slowly.",
        "Brust am Polster. Die Griffe zum Körper ziehen und langsam zurücklassen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "seated-cable-row", "Seated cable row", "Rudern am Kabelzug", WEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, FOREARMS), "cable machine",
        "Sit upright, feet against the plate. Pull the handle to the belly, shoulder blades back, and return with straight arms without leaning back and forth.",
        "Aufrecht sitzen, Füße an der Platte. Den Griff zum Bauch ziehen, Schulterblätter nach hinten, und mit gestreckten Armen zurückführen, ohne mit dem Oberkörper zu schwingen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "one-arm-cable-row", "One-arm cable row", "Rudern am Kabelzug einarmig", WEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, FOREARMS), "cable",
        "Pull the handle towards the hip with one arm. The load is what one arm moves.",
        "Den Griff mit einem Arm zur Hüfte ziehen. Die Last ist die eines Arms.",
        variantOf = "barbell-row",
    ),
    builtin(
        "band-row", "Band row", "Rudern mit Band", REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS), "band",
        "Band fixed in front. Pull the ends towards the body and return slowly.",
        "Das Band ist vorne befestigt. Die Enden zum Körper ziehen und langsam zurückkommen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "inverted-row", "Inverted row", "Rudern am Tisch oder Ring", BODYWEIGHT_REPS, TOTAL, listOf(UPPER_BACK, LATS), listOf(REAR_DELTS, BICEPS, ABS), "low bar or rings",
        "Hang under a low bar with straight body and heels on the floor. Pull the chest to the bar and lower yourself again. The steeper the body, the easier.",
        "Unter einer niedrigen Stange hängen, Körper gestreckt, Fersen am Boden. Die Brust zur Stange ziehen und wieder absenken. Je steiler der Körper, desto leichter.",
        variantOf = "barbell-row",
    ),
    builtin(
        "pendlay-row", "Pendlay row", "Pendlay Row", WEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, LOWER_BACK, FOREARMS), "barbell",
        "Trunk horizontal. Pull the bar from the floor to the chest and set it down after every repetition.",
        "Rumpf waagerecht. Die Stange vom Boden zur Brust ziehen und nach jeder Wiederholung ablegen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "t-bar-row", "T-bar row", "T-Bar-Rudern", WEIGHT_REPS, TOTAL, listOf(LATS, UPPER_BACK), listOf(REAR_DELTS, BICEPS, LOWER_BACK, FOREARMS), "barbell",
        "One end of the bar is fixed on the floor. Bent over, pull the loaded end towards the chest.",
        "Ein Ende der Stange ist am Boden fixiert. Vorgebeugt das beladene Ende zur Brust ziehen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "renegade-row", "Renegade row", "Renegade Row", WEIGHT_REPS, PER_SIDE, listOf(LATS, UPPER_BACK), listOf(ABS, OBLIQUES, BICEPS), "dumbbells",
        "Push-up position on two dumbbells. Pull one at a time to the hip without turning the trunk.",
        "Liegestützposition auf zwei Kurzhanteln. Abwechselnd eine zur Hüfte ziehen, ohne den Rumpf zu drehen.",
        variantOf = "barbell-row",
    ),
    builtin(
        "biceps-curl", "Dumbbell curl", "Bizepscurl mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(BICEPS), listOf(FOREARMS), "dumbbells",
        "Stand with the arms hanging. Bend the elbows and bring the dumbbells to the shoulders without swinging, then lower them. The load is that of one dumbbell.",
        "Im Stand mit hängenden Armen. Die Ellbogen beugen und die Kurzhanteln ohne Schwung zu den Schultern führen, dann senken. Die Last ist die einer Hantel.",
    ),
    builtin(
        "barbell-curl", "Barbell or EZ-bar curl", "Bizepscurl mit Stange", WEIGHT_REPS, TOTAL, listOf(BICEPS), listOf(FOREARMS), "barbell",
        "Hold a straight or EZ bar with the palms up. Bend the elbows and lower the bar slowly.",
        "Eine gerade oder SZ-Stange im Untergriff halten. Die Ellenbogen beugen und die Stange langsam senken.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "machine-curl", "Machine curl", "Bizepscurl am Gerät", WEIGHT_REPS, TOTAL, listOf(BICEPS), listOf(FOREARMS), "machine",
        "Upper arms on the pad. Bend the elbows against the resistance and return slowly.",
        "Oberarme auf dem Polster. Die Ellenbogen gegen den Widerstand beugen und langsam zurückkommen.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "band-curl", "Band curl", "Bizepscurl mit Band", REPS, TOTAL, listOf(BICEPS), listOf(FOREARMS), "band",
        "Stand on the band and bend the elbows, then lower slowly.",
        "Auf dem Band stehen, die Ellenbogen beugen und langsam senken.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "hammer-curl", "Hammer curl", "Hammercurl", WEIGHT_REPS, PER_SIDE, listOf(BICEPS, FOREARMS), emptyList(), "dumbbells",
        "Curl with the palms facing each other and the thumbs up.",
        "Curl mit zueinander gerichteten Handflächen, die Daumen zeigen nach oben.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "incline-curl", "Incline dumbbell curl", "Bizepscurl auf der Schrägbank", WEIGHT_REPS, PER_SIDE, listOf(BICEPS), listOf(FOREARMS), "dumbbells",
        "Lean back on an incline bench with hanging arms. Curl the dumbbells and lower them fully.",
        "Auf der Schrägbank zurücklehnen, die Arme hängen. Die Kurzhanteln curlen und ganz absenken.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "preacher-curl", "Preacher curl", "Scottcurl", WEIGHT_REPS, TOTAL, listOf(BICEPS), listOf(FOREARMS), "barbell",
        "Upper arms on the sloping pad. Curl the weight and lower it slowly.",
        "Oberarme auf dem schrägen Polster. Das Gewicht curlen und langsam senken.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "concentration-curl", "Concentration curl", "Konzentrationscurl", WEIGHT_REPS, TOTAL, listOf(BICEPS), listOf(FOREARMS), "dumbbell",
        "Seated, elbow against the inner thigh. Curl one dumbbell and lower it slowly.",
        "Sitzend, der Ellenbogen lehnt am inneren Oberschenkel. Eine Kurzhantel curlen und langsam senken.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "cable-curl", "Cable curl", "Bizepscurl am Kabelzug", WEIGHT_REPS, TOTAL, listOf(BICEPS), listOf(FOREARMS), "cable",
        "Curl the bar or rope of the low pulley and lower it slowly.",
        "Stange oder Seil am tiefen Kabelzug curlen und langsam senken.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "reverse-curl", "Reverse curl", "Bizepscurl im Obergriff", WEIGHT_REPS, TOTAL, listOf(FOREARMS, BICEPS), emptyList(), "barbell",
        "Curl with the palms facing down.",
        "Curl mit den Handflächen nach unten.",
        variantOf = "biceps-curl",
    ),
    builtin(
        "barbell-shrug", "Barbell shrug", "Schulterheben mit Langhantel", WEIGHT_REPS, TOTAL, listOf(UPPER_BACK), listOf(FOREARMS), "barbell",
        "Hold the bar with straight arms. Raise the shoulders straight up and lower them slowly.",
        "Die Stange mit gestreckten Armen halten. Die Schultern senkrecht hochziehen und langsam senken.",
    ),
    builtin(
        "dumbbell-shrug", "Dumbbell shrug", "Schulterheben mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(UPPER_BACK), listOf(FOREARMS), "dumbbells",
        "Dumbbells beside the body. Raise the shoulders straight up and lower them slowly.",
        "Kurzhanteln neben dem Körper. Die Schultern senkrecht hochziehen und langsam senken.",
        variantOf = "barbell-shrug",
    ),
    builtin(
        "upright-row", "Upright row", "Aufrechtes Rudern", WEIGHT_REPS, TOTAL, listOf(SIDE_DELTS, UPPER_BACK), listOf(BICEPS, FRONT_DELTS), "barbell",
        "Pull the bar up along the body to chest height, elbows leading, and lower it slowly.",
        "Die Stange am Körper entlang bis auf Brusthöhe ziehen, die Ellenbogen führen, und langsam senken.",
    ),
    builtin(
        "wrist-curl", "Wrist curl", "Handgelenkbeugen", WEIGHT_REPS, TOTAL, listOf(FOREARMS), emptyList(), "barbell",
        "Forearms supported, palms up. Bend the wrists upwards and lower them slowly.",
        "Unterarme aufgelegt, Handflächen nach oben. Die Handgelenke nach oben beugen und langsam senken.",
    ),
    builtin(
        "reverse-wrist-curl", "Reverse wrist curl", "Handgelenkstrecken", WEIGHT_REPS, TOTAL, listOf(FOREARMS), emptyList(), "barbell",
        "Forearms supported, palms down. Raise the backs of the hands and lower them slowly.",
        "Unterarme aufgelegt, Handflächen nach unten. Die Handrücken heben und langsam senken.",
        variantOf = "wrist-curl",
    ),
)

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
import malteish.athlete.strength.Muscle.CHEST
import malteish.athlete.strength.Muscle.FOREARMS
import malteish.athlete.strength.Muscle.FRONT_DELTS
import malteish.athlete.strength.Muscle.GLUTES
import malteish.athlete.strength.Muscle.LATS
import malteish.athlete.strength.Muscle.OBLIQUES
import malteish.athlete.strength.Muscle.QUADRICEPS
import malteish.athlete.strength.Muscle.REAR_DELTS
import malteish.athlete.strength.Muscle.ROTATOR_CUFF
import malteish.athlete.strength.Muscle.SIDE_DELTS
import malteish.athlete.strength.Muscle.TRICEPS
import malteish.athlete.strength.Muscle.UPPER_BACK

/** Pushing exercises for chest, shoulders and triceps. */
internal val pushExercises: List<Exercise> = listOf(
    builtin(
        "bench-press", "Bench press", "Bankdrücken", WEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), "barbell, bench",
        "Lie on the bench, eyes under the bar, feet on the floor. Lower the bar to the lower chest with control and press it back up. Use safety bars or a spotter.",
        "Auf der Bank liegen, Augen unter der Stange, Füße am Boden. Die Stange kontrolliert zur unteren Brust senken und wieder hochdrücken. Mit Sicherungsablage oder Hilfsperson arbeiten.",
    ),
    builtin(
        "incline-bench-press", "Incline bench press", "Schrägbankdrücken mit Langhantel", WEIGHT_REPS, TOTAL, listOf(CHEST, FRONT_DELTS), listOf(TRICEPS), "barbell",
        "Bench at an incline. Lower the bar to the upper chest and press it up again.",
        "Auf der Schrägbank die Stange zur oberen Brust senken und wieder hochdrücken.",
        variantOf = "bench-press",
    ),
    builtin(
        "dumbbell-bench-press", "Dumbbell bench press", "Bankdrücken mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), "dumbbells",
        "Lie on a flat bench, dumbbells beside the chest. Press them up and lower them under control.",
        "Auf der Flachbank liegen, Kurzhanteln neben der Brust. Hochdrücken und kontrolliert senken.",
        variantOf = "bench-press",
    ),
    builtin(
        "incline-dumbbell-press", "Incline dumbbell press", "Schrägbankdrücken mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(CHEST, FRONT_DELTS), listOf(TRICEPS), "dumbbells, incline bench",
        "Bench set to a moderate incline. Press both dumbbells up over the shoulders and lower them to the sides of the chest. The load is that of one dumbbell.",
        "Bank mäßig schräg gestellt. Beide Kurzhanteln über die Schultern drücken und seitlich der Brust absenken. Die Last ist die einer Hantel.",
        variantOf = "bench-press",
    ),
    builtin(
        "smith-bench-press", "Smith machine bench press", "Bankdrücken an der Multipresse", WEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), "Smith machine",
        "Bench press on the guided bar. Lower it to the chest and press it up.",
        "Bankdrücken an der geführten Stange. Zur Brust senken und hochdrücken.",
        variantOf = "bench-press",
    ),
    builtin(
        "machine-chest-press", "Machine chest press", "Brustpresse", WEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), "machine",
        "Handles at chest height. Press them forward and let them back slowly.",
        "Griffe auf Brusthöhe. Nach vorne drücken und langsam zurücklassen.",
        variantOf = "bench-press",
    ),
    builtin(
        "smith-incline-press", "Smith machine incline press", "Schrägbankdrücken an der Multipresse", WEIGHT_REPS, TOTAL, listOf(CHEST, FRONT_DELTS), listOf(TRICEPS), "Smith machine",
        "Incline press on the guided bar. Lower it to the upper chest and press it up.",
        "Schrägbankdrücken an der geführten Stange. Zur oberen Brust senken und hochdrücken.",
        variantOf = "bench-press",
    ),
    builtin(
        "decline-bench-press", "Decline bench press", "Negativbankdrücken mit Langhantel", WEIGHT_REPS, TOTAL, listOf(CHEST), listOf(TRICEPS, FRONT_DELTS), "barbell",
        "Head lower than the hips. Lower the bar to the lower chest and press it up.",
        "Der Kopf liegt tiefer als die Hüfte. Die Stange zur unteren Brust senken und hochdrücken.",
        variantOf = "bench-press",
    ),
    builtin(
        "decline-dumbbell-press", "Decline dumbbell press", "Negativbankdrücken mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(CHEST), listOf(TRICEPS, FRONT_DELTS), "dumbbells",
        "Head lower than the hips, dumbbells beside the lower chest. Press them up and lower them.",
        "Der Kopf liegt tiefer als die Hüfte, Kurzhanteln neben der unteren Brust. Hochdrücken und senken.",
        variantOf = "bench-press",
    ),
    builtin(
        "close-grip-bench-press", "Close-grip bench press", "Enges Bankdrücken", WEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS), "barbell",
        "Hands about shoulder width apart, elbows close to the body. Lower the bar to the chest and press it up.",
        "Hände etwa schulterbreit, Ellenbogen nah am Körper. Die Stange zur Brust senken und hochdrücken.",
        variantOf = "bench-press",
    ),
    builtin(
        "floor-press", "Floor press", "Bankdrücken vom Boden", WEIGHT_REPS, TOTAL, listOf(CHEST, TRICEPS), listOf(FRONT_DELTS), "barbell",
        "Lie on the floor. Lower the bar until the upper arms touch the floor and press it up.",
        "Auf dem Boden liegen. Die Stange senken, bis die Oberarme den Boden berühren, und hochdrücken.",
        variantOf = "bench-press",
    ),
    builtin(
        "push-up", "Push-up", "Liegestütz", BODYWEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS, ABS), null,
        "Hands under the shoulders, body in one line from head to heels. Lower the chest towards the floor and push back up. Added load is optional; a negative load means support.",
        "Hände unter den Schultern, Körper von Kopf bis Ferse in einer Linie. Die Brust Richtung Boden senken und wieder hochdrücken. Zusatzlast ist möglich; eine negative Last bedeutet Unterstützung.",
    ),
    builtin(
        "incline-push-up", "Incline push-up", "Liegestütz mit erhöhten Händen", BODYWEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS, ABS), "bench",
        "Push-up with the hands on a raised surface. The higher it is, the easier it gets.",
        "Liegestütz mit den Händen auf einer Erhöhung. Je höher sie ist, desto leichter wird es.",
        variantOf = "push-up",
    ),
    builtin(
        "decline-push-up", "Decline push-up", "Liegestütz mit erhöhten Füßen", BODYWEIGHT_REPS, TOTAL, listOf(CHEST, FRONT_DELTS), listOf(TRICEPS, ABS), "bench",
        "Push-up with the feet on a raised surface. Keep the body in one line.",
        "Liegestütz mit den Füßen auf einer Erhöhung. Den Körper in einer Linie halten.",
        variantOf = "push-up",
    ),
    builtin(
        "ring-push-up", "Ring push-up", "Liegestütz an Ringen", BODYWEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS, ABS), "rings",
        "Push-up with the hands in low rings. Keep the rings still and close to the body.",
        "Liegestütz mit den Händen in tief hängenden Ringen. Die Ringe ruhig und nah am Körper halten.",
        variantOf = "push-up",
    ),
    builtin(
        "knee-push-up", "Knee push-up", "Liegestütz auf Knien", BODYWEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), null,
        "Push-up from the knees. Shoulders, hips and knees stay in one line.",
        "Liegestütz von den Knien aus. Schultern, Hüfte und Knie bleiben in einer Linie.",
        variantOf = "push-up",
    ),
    builtin(
        "pike-push-up", "Pike push-up", "Pike-Liegestütz", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(TRICEPS, UPPER_BACK, CHEST), null,
        "Hips high, trunk as upright as possible. Lower the head between or in front of the hands and push up again.",
        "Hüfte hoch, Rumpf möglichst senkrecht. Den Kopf zwischen oder vor die Hände senken und wieder hochdrücken.",
        variantOf = "push-up",
    ),
    builtin(
        "diamond-push-up", "Diamond push-up", "Enger Liegestütz", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS, ABS), null,
        "Push-up with the hands close together under the chest and the elbows near the body.",
        "Liegestütz mit eng gesetzten Händen unter der Brust, Ellenbogen nah am Körper.",
        variantOf = "push-up",
    ),
    builtin(
        "archer-push-up", "Archer push-up", "Archer-Liegestütz", BODYWEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS, ABS, OBLIQUES), null,
        "Hands wide. Lower towards one hand while the other arm stays straight, then push up and change sides.",
        "Hände weit auseinander. Zu einer Hand absenken, der andere Arm bleibt gestreckt, dann hochdrücken und die Seite wechseln.",
        variantOf = "push-up",
    ),
    builtin(
        "one-arm-push-up", "One-arm push-up", "Einarmiger Liegestütz", BODYWEIGHT_REPS, TOTAL, listOf(CHEST, TRICEPS), listOf(FRONT_DELTS, ABS, OBLIQUES), null,
        "Feet wide, one hand under the chest. Lower and push up without turning the trunk.",
        "Füße weit auseinander, eine Hand unter der Brust. Absenken und hochdrücken, ohne den Rumpf zu verdrehen.",
        variantOf = "push-up",
        category = SKILL,
    ),
    builtin(
        "pseudo-planche-push-up", "Pseudo planche push-up", "Pseudo-Planche-Liegestütz", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS, CHEST), listOf(TRICEPS, ABS), null,
        "Hands beside the waist, shoulders in front of the hands. Do push-ups while keeping this lean.",
        "Hände auf Höhe der Taille, Schultern vor den Händen. Liegestütze machen und diese Vorlage halten.",
        variantOf = "push-up",
    ),
    builtin(
        "chest-fly-machine", "Machine chest fly", "Butterfly am Gerät", WEIGHT_REPS, TOTAL, listOf(CHEST), listOf(FRONT_DELTS), "machine",
        "Arms out to the sides, elbows slightly bent. Bring the handles together in front of the chest and return slowly.",
        "Arme seitlich, Ellenbogen leicht gebeugt. Die Griffe vor der Brust zusammenführen und langsam zurückkommen.",
    ),
    builtin(
        "cable-chest-fly", "Cable chest fly", "Butterfly am Kabelzug", WEIGHT_REPS, PER_SIDE, listOf(CHEST), listOf(FRONT_DELTS), "cable",
        "Stand between two pulleys. Bring the hands together in front of the body with slightly bent elbows.",
        "Zwischen zwei Kabelzügen stehen. Die Hände mit leicht gebeugten Ellenbogen vor dem Körper zusammenführen.",
        variantOf = "chest-fly-machine",
    ),
    builtin(
        "dumbbell-chest-fly", "Dumbbell chest fly", "Fliegende mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(CHEST), listOf(FRONT_DELTS), "dumbbells",
        "Lie on a bench, dumbbells above the chest. Open the arms in a wide arc and close them again.",
        "Auf der Bank liegen, Kurzhanteln über der Brust. Die Arme in weitem Bogen öffnen und wieder schließen.",
        variantOf = "chest-fly-machine",
    ),
    builtin(
        "incline-dumbbell-fly", "Incline dumbbell fly", "Fliegende auf der Schrägbank", WEIGHT_REPS, PER_SIDE, listOf(CHEST), listOf(FRONT_DELTS), "dumbbells",
        "Dumbbell fly on an incline bench. Open the arms in a wide arc and close them again.",
        "Fliegende auf der Schrägbank. Die Arme in weitem Bogen öffnen und wieder schließen.",
        variantOf = "chest-fly-machine",
    ),
    builtin(
        "dumbbell-pullover", "Dumbbell pullover", "Überzug mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(LATS, ABS), listOf(CHEST, TRICEPS), "dumbbells",
        "Lie on your back, dumbbells above the chest with straight arms. Lower them behind the head while the lower back stays down and bring them back up.",
        "Rückenlage, Kurzhanteln mit gestreckten Armen über der Brust. Hinter den Kopf senken, der untere Rücken bleibt unten, und wieder hochführen.",
    ),
    builtin(
        "dip", "Dip", "Dip", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS), "parallel bars",
        "Support yourself on straight arms between parallel bars. Lower the body by bending the elbows as far as is comfortable for the shoulders and press back up.",
        "Mit gestreckten Armen zwischen zwei Holmen stützen. Den Körper durch Beugen der Ellbogen so weit absenken, wie es für die Schultern angenehm ist, und wieder hochdrücken.",
    ),
    builtin(
        "straight-bar-dip", "Straight bar dip", "Dip an der Reckstange", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS, ABS), "pull-up bar",
        "Support yourself above a single bar. Lower the chest to the bar and push up until the arms are straight.",
        "Über einer einzelnen Stange stützen. Die Brust zur Stange senken und hochdrücken, bis die Arme gestreckt sind.",
        variantOf = "dip",
    ),
    builtin(
        "band-assisted-dip", "Band-assisted dip", "Dip mit Band", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS), "band",
        "Dip with a band under the knees or feet that takes part of the weight. Enter the support as a negative load if you know it.",
        "Dip mit einem Band unter Knien oder Füßen, das einen Teil des Gewichts trägt. Die Hilfe als negative Last eintragen, falls bekannt.",
        variantOf = "dip",
    ),
    builtin(
        "ring-dip", "Ring dip", "Dip an Ringen", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS), "rings",
        "Dip between two rings. Keep the rings close to the body and turn them out slightly at the top.",
        "Dip zwischen zwei Ringen. Die Ringe nah am Körper halten und oben leicht nach außen drehen.",
        variantOf = "dip",
    ),
    builtin(
        "russian-dip", "Russian dip", "Russian Dip", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS), listOf(CHEST, FRONT_DELTS), "parallel bars",
        "From a dip, move back until the forearms rest on the bars, then come forward and push up.",
        "Aus dem Dip nach hinten gehen, bis die Unterarme aufliegen, dann nach vorne kommen und hochdrücken.",
        variantOf = "dip",
        category = SKILL,
    ),
    builtin(
        "machine-assisted-dip", "Machine-assisted dip", "Dip am Gerät mit Unterstützung", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS, CHEST), listOf(FRONT_DELTS), "machine",
        "Dip on a machine that carries part of the weight. Enter the support as a negative load.",
        "Dip an einem Gerät, das einen Teil des Gewichts trägt. Die Hilfe als negative Last eintragen.",
        variantOf = "dip",
    ),
    builtin(
        "bench-dip", "Bench dip", "Dip an der Bank", BODYWEIGHT_REPS, TOTAL, listOf(TRICEPS), listOf(CHEST, FRONT_DELTS), "bench",
        "Hands on a bench behind you, feet in front. Bend the elbows and push up again.",
        "Hände hinter dem Körper auf der Bank, Füße davor. Die Ellenbogen beugen und wieder hochdrücken.",
        variantOf = "dip",
    ),
    builtin(
        "support-hold", "Parallel bar support hold", "Stütz am Barren halten", BODYWEIGHT_TIME, TOTAL, listOf(TRICEPS), listOf(FRONT_DELTS, CHEST, LATS), "parallel bars",
        "Hold yourself on parallel bars with straight arms. Push the shoulders down and keep the body still.",
        "Mit gestreckten Armen am Barren stützen. Die Schultern nach unten drücken und den Körper ruhig halten.",
    ),
    builtin(
        "ring-support-hold", "Ring support hold", "Stütz an Ringen halten", BODYWEIGHT_TIME, TOTAL, listOf(TRICEPS), listOf(CHEST, FRONT_DELTS, ABS), "rings",
        "Hold yourself above the rings with straight arms. Turn the rings out as far as you can control.",
        "Mit gestreckten Armen über den Ringen stützen. Die Ringe so weit nach außen drehen, wie es kontrolliert geht.",
        variantOf = "support-hold",
        category = SKILL,
    ),
    builtin(
        "overhead-press", "Overhead press", "Schulterdrücken stehend mit Langhantel", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS, UPPER_BACK, ABS), "barbell",
        "Stand with the bar on the front of the shoulders. Press it straight up until the arms are locked out above the head, then lower it to the shoulders. Keep the trunk tight.",
        "Im Stand, Stange vorne auf den Schultern. Senkrecht nach oben drücken, bis die Arme über dem Kopf gestreckt sind, dann zu den Schultern absenken. Rumpf fest halten.",
    ),
    builtin(
        "dumbbell-shoulder-press", "Dumbbell shoulder press", "Schulterdrücken sitzend mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS), "dumbbells",
        "Seated, dumbbells at shoulder height. Press them up until the arms are straight and lower them under control.",
        "Sitzend, Kurzhanteln auf Schulterhöhe. Nach oben drücken, bis die Arme gestreckt sind, und kontrolliert senken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "curl-press", "Dumbbell curl to press", "Bizepscurl mit Schulterdrücken", WEIGHT_REPS, PER_SIDE, listOf(BICEPS, FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS, FOREARMS), "dumbbells",
        "Curl the dumbbells to the shoulders and press them up over the head. Lower them the same way.",
        "Die Kurzhanteln zu den Schultern curlen und über den Kopf drücken. Auf demselben Weg senken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "seated-barbell-press", "Seated barbell press", "Schulterdrücken sitzend mit Langhantel", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS), "barbell",
        "Seated, bar in front of the shoulders. Press it up over the head and lower it again.",
        "Sitzend, Stange vor den Schultern. Über den Kopf drücken und wieder senken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "standing-dumbbell-press", "Standing dumbbell press", "Schulterdrücken stehend mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS, ABS), "dumbbells",
        "Standing, dumbbells at shoulder height. Press them up over the head and keep the trunk tight.",
        "Im Stand, Kurzhanteln auf Schulterhöhe. Über den Kopf drücken und den Rumpf fest halten.",
        variantOf = "overhead-press",
    ),
    builtin(
        "smith-seated-press", "Seated Smith machine press", "Schulterdrücken sitzend an der Multipresse", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS), "Smith machine",
        "Seated under the guided bar. Press it up over the head and lower it to about chin height.",
        "Sitzend unter der geführten Stange. Über den Kopf drücken und bis etwa Kinnhöhe senken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "smith-standing-press", "Standing Smith machine press", "Schulterdrücken stehend an der Multipresse", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS, ABS), "Smith machine",
        "Standing under the guided bar. Press it up over the head and lower it to the shoulders.",
        "Stehend unter der geführten Stange. Über den Kopf drücken und zu den Schultern senken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "machine-shoulder-press", "Machine shoulder press", "Schulterdrücken am Gerät", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS), "machine",
        "Handles at shoulder height. Press them up and lower them slowly.",
        "Griffe auf Schulterhöhe. Nach oben drücken und langsam senken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "one-arm-kettlebell-press", "One-arm kettlebell press", "Schulterdrücken einarmig mit Kettlebell", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS, OBLIQUES), "kettlebell",
        "Kettlebell in front of the shoulder. Press it up with one arm without leaning to the side.",
        "Kettlebell vor der Schulter. Mit einem Arm hochdrücken, ohne zur Seite zu kippen.",
        variantOf = "overhead-press",
    ),
    builtin(
        "arnold-press", "Arnold press", "Arnold Press", WEIGHT_REPS, PER_SIDE, listOf(FRONT_DELTS, SIDE_DELTS), listOf(TRICEPS), "dumbbells",
        "Start with the palms facing you at chin height. Turn the hands outwards while pressing up and back while lowering.",
        "Mit den Handflächen zu sich auf Kinnhöhe beginnen. Beim Hochdrücken nach außen drehen, beim Senken zurück.",
        variantOf = "overhead-press",
    ),
    builtin(
        "push-press", "Push press", "Push Press", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS, QUADRICEPS, GLUTES), "barbell",
        "Bar on the shoulders. Dip slightly with the legs, drive up and finish the press with the arms.",
        "Stange auf den Schultern. Kurz in die Knie gehen, aus den Beinen Schwung holen und mit den Armen fertig drücken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "landmine-press", "Landmine press", "Landmine Press", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(CHEST, TRICEPS, ABS), "barbell",
        "One end of the bar is fixed on the floor. Press the other end up and forward from the shoulder.",
        "Ein Ende der Stange ist am Boden fixiert. Das andere Ende von der Schulter nach vorne oben drücken.",
        variantOf = "overhead-press",
    ),
    builtin(
        "lateral-raise", "Lateral raise", "Seitheben", WEIGHT_REPS, PER_SIDE, listOf(SIDE_DELTS), listOf(UPPER_BACK), "dumbbells",
        "Stand with a dumbbell in each hand. Raise the arms out to the sides up to shoulder height with slightly bent elbows and lower them slowly. The load is that of one dumbbell.",
        "Im Stand eine Kurzhantel in jeder Hand. Die Arme mit leicht gebeugten Ellbogen seitlich bis auf Schulterhöhe heben und langsam senken. Die Last ist die einer Hantel.",
    ),
    builtin(
        "cable-lateral-raise", "Cable lateral raise", "Seitheben am Kabelzug", WEIGHT_REPS, PER_SIDE, listOf(SIDE_DELTS), listOf(UPPER_BACK), "cable",
        "Raise the arm to the side up to shoulder height against the cable and lower it slowly.",
        "Den Arm gegen den Kabelzug seitlich bis auf Schulterhöhe heben und langsam senken.",
        variantOf = "lateral-raise",
    ),
    builtin(
        "band-lateral-raise", "Band lateral raise", "Seitheben mit Band", REPS, TOTAL, listOf(SIDE_DELTS), listOf(UPPER_BACK), "band",
        "Stand on the band and raise the arms to the sides up to shoulder height.",
        "Auf dem Band stehen und die Arme seitlich bis auf Schulterhöhe heben.",
        variantOf = "lateral-raise",
    ),
    builtin(
        "machine-lateral-raise", "Machine lateral raise", "Seitheben am Gerät", WEIGHT_REPS, TOTAL, listOf(SIDE_DELTS), listOf(UPPER_BACK), "machine",
        "Pads against the arms. Raise them to the sides up to shoulder height and lower them slowly.",
        "Polster an den Armen. Seitlich bis auf Schulterhöhe heben und langsam senken.",
        variantOf = "lateral-raise",
    ),
    builtin(
        "front-raise", "Dumbbell front raise", "Frontheben mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(FRONT_DELTS), listOf(SIDE_DELTS), "dumbbells",
        "Raise the dumbbells in front of the body up to shoulder height and lower them slowly.",
        "Die Kurzhanteln vor dem Körper bis auf Schulterhöhe heben und langsam senken.",
    ),
    builtin(
        "plate-front-raise", "Plate front raise", "Frontheben mit Scheibe", WEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(SIDE_DELTS), "weight plate",
        "Hold a plate with both hands and raise it in front of the body up to shoulder height.",
        "Eine Scheibe mit beiden Händen halten und vor dem Körper bis auf Schulterhöhe heben.",
        variantOf = "front-raise",
    ),
    builtin(
        "reverse-fly-machine", "Machine reverse fly", "Reverse Fly am Gerät", WEIGHT_REPS, TOTAL, listOf(REAR_DELTS), listOf(UPPER_BACK), "machine",
        "Chest against the pad. Move the handles out and back at shoulder height and return slowly.",
        "Brust am Polster. Die Griffe auf Schulterhöhe nach außen hinten führen und langsam zurückkommen.",
    ),
    builtin(
        "cable-reverse-fly", "Cable reverse fly", "Reverse Fly am Kabelzug", WEIGHT_REPS, PER_SIDE, listOf(REAR_DELTS), listOf(UPPER_BACK), "cable",
        "Cross the cables and pull them out and back with almost straight arms.",
        "Die Kabel über Kreuz greifen und mit fast gestreckten Armen nach außen hinten ziehen.",
        variantOf = "reverse-fly-machine",
    ),
    builtin(
        "band-reverse-fly", "Band reverse fly", "Reverse Fly mit Band", REPS, TOTAL, listOf(REAR_DELTS), listOf(UPPER_BACK), "band",
        "Band fixed in front. Pull both ends out and back with almost straight arms.",
        "Das Band ist vorne befestigt. Beide Enden mit fast gestreckten Armen nach außen hinten ziehen.",
        variantOf = "reverse-fly-machine",
    ),
    builtin(
        "dumbbell-reverse-fly", "Dumbbell reverse fly", "Reverse Fly mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(REAR_DELTS), listOf(UPPER_BACK), "dumbbells",
        "Bend forward or lie on an incline bench. Raise the dumbbells out to the sides and lower them slowly.",
        "Vorgebeugt oder bäuchlings auf der Schrägbank die Kurzhanteln seitlich heben und langsam senken.",
        variantOf = "reverse-fly-machine",
    ),
    builtin(
        "band-pull-apart", "Band pull-apart", "Band auseinanderziehen", REPS, TOTAL, listOf(REAR_DELTS, UPPER_BACK), listOf(ROTATOR_CUFF), "band",
        "Hold the band in front of the chest and pull it apart until it touches the chest.",
        "Das Band vor der Brust halten und auseinanderziehen, bis es die Brust berührt.",
        variantOf = "reverse-fly-machine",
    ),
    builtin(
        "face-pull", "Face pull", "Face Pull", WEIGHT_REPS, TOTAL, listOf(REAR_DELTS, UPPER_BACK), listOf(ROTATOR_CUFF, BICEPS), "cable",
        "Rope at head height. Pull it towards the face with high elbows and turn the hands back at the end.",
        "Das Seil auf Kopfhöhe. Mit hohen Ellenbogen zum Gesicht ziehen und die Hände am Ende nach hinten drehen.",
    ),
    builtin(
        "y-raise", "Y raise", "Y-Raise", WEIGHT_REPS, PER_SIDE, listOf(UPPER_BACK), listOf(REAR_DELTS, SIDE_DELTS, ROTATOR_CUFF), "dumbbells",
        "Lie on your front or bend forward. Raise the straight arms diagonally so that they form a Y with the trunk.",
        "Bäuchlings oder vorgebeugt die gestreckten Arme schräg nach vorne heben, sodass sie mit dem Rumpf ein Y bilden.",
    ),
    builtin(
        "band-external-rotation", "Band shoulder external rotation", "Schulter-Außenrotation mit Band", REPS, TOTAL, listOf(ROTATOR_CUFF), listOf(REAR_DELTS), "band",
        "Elbow at the side, bent at a right angle. Turn the forearm outwards against the band and return slowly.",
        "Der Ellenbogen liegt rechtwinklig gebeugt am Körper. Den Unterarm gegen das Band nach außen drehen und langsam zurückkommen.",
    ),
    builtin(
        "cable-external-rotation", "Cable shoulder external rotation", "Schulter-Außenrotation am Kabelzug", WEIGHT_REPS, TOTAL, listOf(ROTATOR_CUFF), listOf(REAR_DELTS), "cable",
        "Elbow at the side, bent at a right angle. Turn the forearm outwards against the cable.",
        "Der Ellenbogen liegt rechtwinklig gebeugt am Körper. Den Unterarm gegen den Kabelzug nach außen drehen.",
        variantOf = "band-external-rotation",
    ),
    builtin(
        "internal-rotation", "Shoulder internal rotation", "Schulter-Innenrotation", WEIGHT_REPS, TOTAL, listOf(ROTATOR_CUFF), listOf(CHEST), "cable",
        "Elbow at the side, bent at a right angle. Turn the forearm inwards against the resistance.",
        "Der Ellenbogen liegt rechtwinklig gebeugt am Körper. Den Unterarm gegen den Widerstand nach innen drehen.",
        variantOf = "band-external-rotation",
    ),
    builtin(
        "triceps-pushdown", "Triceps pushdown", "Trizepsdrücken am Kabelzug", WEIGHT_REPS, TOTAL, listOf(TRICEPS), emptyList(), "cable machine",
        "Stand at the cable, elbows at your sides. Push the handle down until the arms are straight and let it come back up to about chest height.",
        "Am Kabelzug stehen, Ellbogen am Körper. Den Griff nach unten drücken, bis die Arme gestreckt sind, und bis etwa Brusthöhe zurückkommen lassen.",
    ),
    builtin(
        "band-triceps-pushdown", "Band triceps pushdown", "Trizepsdrücken mit Band", REPS, TOTAL, listOf(TRICEPS), emptyList(), "band",
        "Band fixed above. Push it down until the elbows are straight, upper arms stay still.",
        "Das Band ist oben befestigt. Nach unten drücken, bis die Ellenbogen gestreckt sind, die Oberarme bleiben ruhig.",
        variantOf = "triceps-pushdown",
    ),
    builtin(
        "overhead-triceps-extension", "Overhead triceps extension", "Trizepsstrecken über Kopf mit Kurzhantel", WEIGHT_REPS, TOTAL, listOf(TRICEPS), emptyList(), "dumbbell",
        "Hold a dumbbell above the head with both hands. Lower it behind the head and straighten the elbows again.",
        "Eine Kurzhantel mit beiden Händen über dem Kopf halten. Hinter den Kopf senken und die Ellenbogen wieder strecken.",
        variantOf = "triceps-pushdown",
    ),
    builtin(
        "cable-overhead-extension", "Cable overhead triceps extension", "Trizepsstrecken über Kopf am Kabelzug", WEIGHT_REPS, TOTAL, listOf(TRICEPS), emptyList(), "cable",
        "Face away from the pulley, rope behind the head. Straighten the elbows upwards or forwards.",
        "Mit dem Rücken zum Kabelzug, das Seil hinter dem Kopf. Die Ellenbogen nach oben oder vorne strecken.",
        variantOf = "triceps-pushdown",
    ),
    builtin(
        "skull-crusher", "Skull crusher", "Trizepsstrecken liegend", WEIGHT_REPS, TOTAL, listOf(TRICEPS), emptyList(), "barbell",
        "Lie on a bench, bar above the chest. Lower it towards the forehead by bending the elbows and straighten them again.",
        "Auf der Bank liegen, Stange über der Brust. Durch Beugen der Ellenbogen zur Stirn senken und wieder strecken.",
        variantOf = "triceps-pushdown",
    ),
    builtin(
        "triceps-kickback", "Triceps kickback", "Trizeps-Kickback", WEIGHT_REPS, PER_SIDE, listOf(TRICEPS), emptyList(), "dumbbells",
        "Bent over, upper arms beside the body. Straighten the elbows backwards and return slowly.",
        "Vorgebeugt, Oberarme am Körper. Die Ellenbogen nach hinten strecken und langsam zurückkommen.",
        variantOf = "triceps-pushdown",
    ),
)

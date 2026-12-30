package malteish.athlete.strength

import malteish.athlete.plan.MeasurementProfile.BODYWEIGHT_REPS
import malteish.athlete.plan.MeasurementProfile.DISTANCE_TIME
import malteish.athlete.plan.MeasurementProfile.DISTANCE_WEIGHT
import malteish.athlete.plan.MeasurementProfile.REPS
import malteish.athlete.plan.MeasurementProfile.TIME
import malteish.athlete.plan.MeasurementProfile.WEIGHT_REPS
import malteish.athlete.plan.MeasurementProfile.WEIGHT_TIME
import malteish.athlete.strength.ExerciseCategory.ENDURANCE
import malteish.athlete.strength.ExerciseCategory.MOBILITY
import malteish.athlete.strength.ExerciseCategory.WELLNESS
import malteish.athlete.strength.LoadConvention.PER_SIDE
import malteish.athlete.strength.LoadConvention.TOTAL
import malteish.athlete.strength.Muscle.ABDUCTORS
import malteish.athlete.strength.Muscle.ABS
import malteish.athlete.strength.Muscle.ADDUCTORS
import malteish.athlete.strength.Muscle.CALVES
import malteish.athlete.strength.Muscle.CHEST
import malteish.athlete.strength.Muscle.FEET
import malteish.athlete.strength.Muscle.FOREARMS
import malteish.athlete.strength.Muscle.FRONT_DELTS
import malteish.athlete.strength.Muscle.GLUTES
import malteish.athlete.strength.Muscle.HAMSTRINGS
import malteish.athlete.strength.Muscle.HIP_FLEXORS
import malteish.athlete.strength.Muscle.LATS
import malteish.athlete.strength.Muscle.LOWER_BACK
import malteish.athlete.strength.Muscle.OBLIQUES
import malteish.athlete.strength.Muscle.QUADRICEPS
import malteish.athlete.strength.Muscle.SIDE_DELTS
import malteish.athlete.strength.Muscle.TRICEPS
import malteish.athlete.strength.Muscle.UPPER_BACK

/** Trunk, whole body, balance, endurance equipment and sauna. */
internal val otherExercises: List<Exercise> = listOf(
    builtin(
        "crunch", "Crunch", "Crunch", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(OBLIQUES), null,
        "Lie on your back with bent knees. Roll the shoulder blades off the floor and lower them slowly.",
        "Rückenlage, Knie gebeugt. Die Schulterblätter vom Boden aufrollen und langsam senken.",
    ),
    builtin(
        "machine-crunch", "Machine crunch", "Crunch am Gerät", WEIGHT_REPS, TOTAL, listOf(ABS), listOf(OBLIQUES), "machine",
        "Roll the trunk forward against the resistance and return slowly.",
        "Den Rumpf gegen den Widerstand nach vorne einrollen und langsam zurückkommen.",
        variantOf = "crunch",
    ),
    builtin(
        "cable-crunch", "Cable crunch", "Crunch am Kabelzug", WEIGHT_REPS, TOTAL, listOf(ABS), listOf(OBLIQUES), "cable",
        "Kneel at the high pulley, rope beside the head. Roll the trunk in towards the thighs and return slowly.",
        "Am hohen Kabelzug knien, das Seil neben dem Kopf. Den Rumpf Richtung Oberschenkel einrollen und langsam zurückkommen.",
        variantOf = "crunch",
    ),
    builtin(
        "band-crunch", "Band crunch", "Crunch mit Band", REPS, TOTAL, listOf(ABS), listOf(OBLIQUES), "band",
        "Kneel under a fixed band and roll the trunk in against it.",
        "Unter einem befestigten Band knien und den Rumpf dagegen einrollen.",
        variantOf = "crunch",
    ),
    builtin(
        "reverse-crunch", "Reverse crunch", "Reverse Crunch", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS), null,
        "Lie on your back, knees bent. Roll the pelvis up towards the chest and lower it slowly.",
        "Rückenlage, Knie gebeugt. Das Becken Richtung Brust aufrollen und langsam senken.",
        variantOf = "crunch",
    ),
    builtin(
        "lying-hip-raise", "Lying hip raise", "Becken heben mit senkrechten Beinen", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS), null,
        "Lie on your back with the legs straight up. Lift the pelvis off the floor towards the ceiling and lower it slowly.",
        "Rückenlage, Beine senkrecht nach oben. Das Becken Richtung Decke vom Boden heben und langsam senken.",
        variantOf = "crunch",
    ),
    builtin(
        "sit-up", "Sit-up", "Sit-up", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS), null,
        "Lie on your back with bent knees. Sit up fully and lower yourself slowly.",
        "Rückenlage, Knie gebeugt. Ganz aufsetzen und langsam ablegen.",
        variantOf = "crunch",
    ),
    builtin(
        "bicycle-crunch", "Bicycle crunch", "Fahrrad-Crunch", REPS, TOTAL, listOf(OBLIQUES, ABS), listOf(HIP_FLEXORS), null,
        "Bring one elbow and the opposite knee together in turn while the other leg stretches out.",
        "Abwechselnd einen Ellenbogen und das gegenüberliegende Knie zusammenführen, das andere Bein streckt sich.",
        variantOf = "crunch",
    ),
    builtin(
        "v-up", "V-up", "Klappmesser", BODYWEIGHT_REPS, TOTAL, listOf(ABS, HIP_FLEXORS), emptyList(), null,
        "Lie stretched out. Raise trunk and straight legs at the same time and touch the feet.",
        "Gestreckt liegen. Rumpf und gestreckte Beine gleichzeitig heben und die Füße berühren.",
        variantOf = "crunch",
    ),
    builtin(
        "leg-raise", "Leg raise", "Beinheben", BODYWEIGHT_REPS, TOTAL, listOf(ABS, HIP_FLEXORS), emptyList(), null,
        "Lie on your back. Raise the straight legs and lower them slowly without arching the lower back.",
        "Rückenlage. Die gestreckten Beine heben und langsam senken, ohne ins Hohlkreuz zu gehen.",
    ),
    builtin(
        "captains-chair-leg-raise", "Captain's chair leg raise", "Beinheben an der Rückenstütze", BODYWEIGHT_REPS, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(FOREARMS), "captain's chair",
        "Forearms on the supports, back against the pad. Raise the legs and lower them slowly.",
        "Unterarme auf den Stützen, Rücken am Polster. Die Beine heben und langsam senken.",
        variantOf = "leg-raise",
    ),
    builtin(
        "hanging-knee-raise", "Hanging knee raise", "Knieheben im Hang", REPS, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(FOREARMS), "pull-up bar",
        "Hang from a bar with straight arms. Raise the knees towards the chest without swinging and lower them slowly.",
        "Mit gestreckten Armen an einer Stange hängen. Die Knie ohne Schwung zur Brust heben und langsam senken.",
        variantOf = "leg-raise",
    ),
    builtin(
        "toes-to-bar", "Toes to bar", "Toes to Bar", BODYWEIGHT_REPS, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(LATS, FOREARMS), "pull-up bar",
        "Hang from the bar and raise the feet until they touch it. Lower them slowly.",
        "An der Stange hängen und die Füße heben, bis sie die Stange berühren. Langsam senken.",
        variantOf = "leg-raise",
    ),
    builtin(
        "hanging-leg-raise", "Hanging leg raise", "Beinheben im Hang", BODYWEIGHT_REPS, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(FOREARMS), "pull-up bar",
        "Hang from the bar. Raise the straight legs at least to the horizontal and lower them without swinging.",
        "An der Stange hängen. Die gestreckten Beine mindestens bis zur Waagerechten heben und ohne Schwung senken.",
        variantOf = "leg-raise",
    ),
    builtin(
        "windshield-wiper", "Windshield wiper", "Scheibenwischer", BODYWEIGHT_REPS, TOTAL, listOf(OBLIQUES, ABS), listOf(LATS, FOREARMS), "pull-up bar",
        "Hang with the legs up and move them from side to side like a wiper.",
        "Im Hang die Beine oben halten und wie einen Scheibenwischer von Seite zu Seite führen.",
        variantOf = "leg-raise",
    ),
    builtin(
        "plank", "Plank", "Unterarmstütz", TIME, TOTAL, listOf(ABS), listOf(FRONT_DELTS, OBLIQUES), null,
        "Support yourself on the forearms and toes, body in one line. Hold the position and breathe normally. The time is the duration of the hold.",
        "Auf Unterarmen und Zehen stützen, Körper in einer Linie. Die Position halten und normal atmen. Die Zeit ist die Haltedauer.",
    ),
    builtin(
        "weighted-plank", "Weighted plank", "Unterarmstütz mit Zusatzlast", WEIGHT_TIME, TOTAL, listOf(ABS), listOf(FRONT_DELTS, OBLIQUES), "weight plate",
        "A plank with a plate placed on the upper back by a partner. Enter the load and the duration of the hold.",
        "Ein Unterarmstütz mit einer Scheibe, die eine zweite Person auf den oberen Rücken legt. Last und Haltedauer eintragen.",
        variantOf = "plank",
    ),
    builtin(
        "side-plank", "Side plank", "Seitstütz", TIME, TOTAL, listOf(OBLIQUES), listOf(ABDUCTORS, SIDE_DELTS), null,
        "Support yourself on one forearm and the side of the feet, hips lifted so the body forms a line. Hold, then switch sides. Enter the time per side.",
        "Auf einem Unterarm und der Fußkante stützen, die Hüfte so heben, dass der Körper eine Linie bildet. Halten, dann die Seite wechseln. Die Zeit je Seite eintragen.",
        variantOf = "plank",
    ),
    builtin(
        "side-plank-hip-lift", "Side plank hip lift", "Seitstütz mit Hüftheben", BODYWEIGHT_REPS, TOTAL, listOf(OBLIQUES), listOf(ABDUCTORS, SIDE_DELTS), null,
        "Side plank on the forearm. Lower the hip towards the floor and lift it again.",
        "Seitstütz auf dem Unterarm. Die Hüfte Richtung Boden senken und wieder heben.",
        variantOf = "plank",
    ),
    builtin(
        "walking-plank", "Walking plank", "Walking Plank", REPS, TOTAL, listOf(ABS), listOf(FRONT_DELTS, TRICEPS, OBLIQUES), null,
        "Move from the forearms to the hands and back, one arm after the other, without swaying the hips.",
        "Von den Unterarmen auf die Hände und zurück wechseln, ein Arm nach dem anderen, ohne mit der Hüfte zu schaukeln.",
        variantOf = "plank",
    ),
    builtin(
        "mountain-climber", "Mountain climber", "Bergsteiger", REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS, FRONT_DELTS), null,
        "Push-up position. Pull the knees towards the chest in turn.",
        "Liegestützposition. Die Knie abwechselnd zur Brust ziehen.",
        variantOf = "plank",
    ),
    builtin(
        "elevated-side-plank-hip-lift", "Feet-elevated side plank hip lift", "Seitstütz mit Hüftheben, Füße erhöht", BODYWEIGHT_REPS, TOTAL, listOf(OBLIQUES, ABDUCTORS), listOf(GLUTES, ADDUCTORS, SIDE_DELTS), "bench",
        "Side plank with the feet on a bench. Lower the hip towards the floor and lift it again while the pelvis stays stable.",
        "Seitstütz mit den Füßen auf einer Bank. Die Hüfte Richtung Boden senken und wieder heben, das Becken bleibt dabei stabil.",
        variantOf = "plank",
    ),
    builtin(
        "hollow-body-hold", "Hollow body hold", "Hollow Body Hold", TIME, TOTAL, listOf(ABS), listOf(HIP_FLEXORS), null,
        "Lie on your back, lower back pressed down. Lift shoulders and straight legs off the floor and hold.",
        "Rückenlage, der untere Rücken bleibt am Boden. Schultern und gestreckte Beine anheben und halten.",
    ),
    builtin(
        "dead-bug", "Dead bug", "Dead Bug", REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS, OBLIQUES), null,
        "Lie on your back, arms up, knees bent. Lower the opposite arm and leg in turn while the back stays down.",
        "Rückenlage, Arme oben, Knie gebeugt. Abwechselnd den Arm und das gegenüberliegende Bein senken, der Rücken bleibt unten.",
    ),
    builtin(
        "bird-dog", "Bird dog", "Bird Dog", REPS, TOTAL, listOf(LOWER_BACK, ABS), listOf(GLUTES, FRONT_DELTS), null,
        "On hands and knees, stretch out the opposite arm and leg and return under control.",
        "Im Vierfüßlerstand den Arm und das gegenüberliegende Bein strecken und kontrolliert zurückkommen.",
    ),
    builtin(
        "ab-wheel-rollout", "Ab wheel rollout", "Bauchroller", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(LATS, HIP_FLEXORS), "ab wheel",
        "Kneel and roll the wheel forward as far as the lower back stays firm, then pull it back.",
        "Knien und das Rad so weit nach vorne rollen, wie der untere Rücken stabil bleibt, dann zurückziehen.",
    ),
    builtin(
        "suspended-rollout", "Ring or suspended rollout", "Ausrollen an Ringen oder Schlingen", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(LATS, HIP_FLEXORS), "rings or suspension trainer",
        "Lean into low rings or slings with straight arms, move the hands forward and pull them back.",
        "Mit gestreckten Armen in Ringe oder Schlingen lehnen, die Hände nach vorne führen und zurückziehen.",
        variantOf = "ab-wheel-rollout",
    ),
    builtin(
        "cable-pallof-press", "Cable Pallof press", "Pallof Press am Kabelzug", WEIGHT_REPS, TOTAL, listOf(OBLIQUES), listOf(ABS), "cable",
        "Stand side-on to the pulley, handle at the chest. Push it forward and do not let the trunk turn.",
        "Seitlich zum Kabelzug stehen, Griff an der Brust. Nach vorne drücken und den Rumpf nicht verdrehen lassen.",
    ),
    builtin(
        "band-pallof-press", "Band Pallof press", "Pallof Press mit Band", REPS, TOTAL, listOf(OBLIQUES), listOf(ABS), "band",
        "Stand side-on to a fixed band, hands at the chest. Push forward and do not let the trunk turn.",
        "Seitlich zu einem befestigten Band stehen, Hände an der Brust. Nach vorne drücken und den Rumpf nicht verdrehen lassen.",
        variantOf = "cable-pallof-press",
    ),
    builtin(
        "cable-torso-rotation", "Cable torso rotation", "Rumpfrotation am Kabelzug", WEIGHT_REPS, TOTAL, listOf(OBLIQUES), listOf(ABS), "cable",
        "Stand side-on to the pulley with almost straight arms. Turn the trunk away from it and return slowly.",
        "Seitlich zum Kabelzug mit fast gestreckten Armen stehen. Den Rumpf wegdrehen und langsam zurückkommen.",
    ),
    builtin(
        "wood-chop", "Cable wood chop", "Holzhacker am Kabelzug", WEIGHT_REPS, TOTAL, listOf(OBLIQUES), listOf(ABS, FRONT_DELTS), "cable",
        "Pull the handle diagonally across the body from high to low or the other way round.",
        "Den Griff schräg vor dem Körper von oben nach unten oder umgekehrt ziehen.",
        variantOf = "cable-torso-rotation",
    ),
    builtin(
        "russian-twist", "Russian twist", "Russian Twist", BODYWEIGHT_REPS, TOTAL, listOf(OBLIQUES), listOf(ABS, HIP_FLEXORS), null,
        "Sit leaning back with bent knees. Turn the trunk from side to side, with or without a weight.",
        "Zurückgelehnt sitzen, Knie gebeugt. Den Rumpf mit oder ohne Gewicht von Seite zu Seite drehen.",
    ),
    builtin(
        "side-bend", "Weighted side bend", "Seitbeuge mit Gewicht", WEIGHT_REPS, TOTAL, listOf(OBLIQUES), listOf(LOWER_BACK, FOREARMS), "dumbbell",
        "Hold a weight on one side. Bend sideways towards it and straighten up again.",
        "Ein Gewicht auf einer Seite halten. Zu dieser Seite neigen und wieder aufrichten.",
    ),
    builtin(
        "farmers-carry", "Farmer's carry", "Farmer's Walk (Gewicht auf beiden Seiten)", DISTANCE_WEIGHT, PER_SIDE, listOf(FOREARMS, UPPER_BACK), listOf(ABS, OBLIQUES, GLUTES), "dumbbells or kettlebells",
        "Pick up a weight in each hand and walk upright with short steps. Enter the distance; the load is that of one weight.",
        "In jeder Hand ein Gewicht aufnehmen und aufrecht mit kurzen Schritten gehen. Die Strecke eintragen; die Last ist die eines Gewichts.",
    ),
    builtin(
        "timed-suitcase-carry", "Suitcase carry for time", "Einseitiges Tragen nach Zeit", WEIGHT_TIME, TOTAL, listOf(OBLIQUES, FOREARMS), listOf(UPPER_BACK, ABS, ABDUCTORS), "dumbbell or kettlebell",
        "Carry a weight on one side and walk upright without leaning. The time is that of one side.",
        "Ein Gewicht auf einer Seite tragen und aufrecht gehen, ohne zu kippen. Die Zeit gilt für eine Seite.",
        variantOf = "farmers-carry",
    ),
    builtin(
        "suitcase-carry", "Suitcase carry", "Einseitiges Tragen nach Strecke", DISTANCE_WEIGHT, TOTAL, listOf(OBLIQUES, FOREARMS), listOf(UPPER_BACK, ABS, ABDUCTORS), "dumbbell or kettlebell",
        "Carry a weight on one side and walk upright without leaning. The distance is that of one side.",
        "Ein Gewicht auf einer Seite tragen und aufrecht gehen, ohne zu kippen. Die Strecke gilt für eine Seite.",
        variantOf = "farmers-carry",
    ),
    builtin(
        "overhead-carry", "Overhead carry", "Tragen über Kopf", DISTANCE_WEIGHT, TOTAL, listOf(FRONT_DELTS, UPPER_BACK), listOf(ABS, OBLIQUES, FOREARMS), "dumbbell or kettlebell",
        "Walk with a weight held above the head with a straight arm.",
        "Mit einem Gewicht gehen, das der gestreckte Arm über dem Kopf hält.",
        variantOf = "farmers-carry",
    ),
    builtin(
        "battle-rope", "Battle rope", "Battle Rope", TIME, TOTAL, listOf(FRONT_DELTS), listOf(FOREARMS, ABS, UPPER_BACK), "rope",
        "Swing the ends of a heavy rope up and down in quick waves with bent knees.",
        "Mit gebeugten Knien die Enden eines schweren Seils in schnellen Wellen auf und ab schwingen.",
    ),
    builtin(
        "hopping", "Hopping in place", "Hüpfen auf der Stelle", REPS, TOTAL, listOf(CALVES), listOf(FEET), null,
        "Small quick hops on both feet, mostly from the ankles.",
        "Kleine schnelle Sprünge auf beiden Füßen, vor allem aus dem Sprunggelenk.",
    ),
    builtin(
        "single-leg-hopping", "Single-leg hopping", "Hüpfen einbeinig", REPS, TOTAL, listOf(CALVES), listOf(FEET, ABDUCTORS), null,
        "Small hops on one foot. The repetitions are those of one side.",
        "Kleine Sprünge auf einem Fuß. Die Wiederholungen gelten für eine Seite.",
        variantOf = "hopping",
    ),
    builtin(
        "box-jump", "Box jump", "Hüpfen auf Erhöhung", REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(CALVES), "box",
        "Jump with both feet onto a raised surface, stand up fully and step down.",
        "Mit beiden Füßen auf eine Erhöhung springen, ganz aufrichten und heruntersteigen.",
        variantOf = "hopping",
    ),
    builtin(
        "squat-jump", "Squat jump", "Sprungkniebeuge", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(CALVES), null,
        "Squat down and jump up as high as possible. Land softly.",
        "In die Hocke gehen und so hoch wie möglich springen. Weich landen.",
        variantOf = "hopping",
    ),
    builtin(
        "broad-jump", "Broad jump", "Standweitsprung", REPS, TOTAL, listOf(GLUTES, QUADRICEPS), listOf(HAMSTRINGS, CALVES), null,
        "Jump forward with both feet as far as possible and land in balance.",
        "Mit beiden Füßen so weit wie möglich nach vorne springen und stabil landen.",
        variantOf = "hopping",
    ),
    builtin(
        "rope-jump", "Rope jumping", "Seilspringen", TIME, TOTAL, listOf(CALVES), listOf(FEET, FOREARMS), "rope",
        "Jump over the rope with small hops, the wrists turn it.",
        "Mit kleinen Sprüngen über das Seil springen, die Handgelenke drehen es.",
        variantOf = "hopping",
    ),
    builtin(
        "runner", "Single-leg hinge with knee drive", "Läufer (Standwaage mit Kniehub)", REPS, TOTAL, listOf(HAMSTRINGS, GLUTES), listOf(ABDUCTORS, LOWER_BACK, FEET), null,
        "Stand on one leg. Bend forward into a standing scale and come up again while the free knee swings to the front.",
        "Auf einem Bein stehen. In die Standwaage vorbeugen und wieder aufrichten, das freie Knie schwingt dabei nach vorne.",
        category = MOBILITY,
    ),
    builtin(
        "standing-scale", "Standing scale", "Standwaage", REPS, TOTAL, listOf(HAMSTRINGS, GLUTES), listOf(ABDUCTORS, LOWER_BACK, FEET), null,
        "Stand on one leg and bend forward until trunk and free leg are horizontal. Come up under control.",
        "Auf einem Bein stehen und vorbeugen, bis Rumpf und freies Bein waagerecht sind. Kontrolliert aufrichten.",
        category = MOBILITY,
    ),
    builtin(
        "single-leg-stand", "Single-leg stand", "Einbeinstand", TIME, TOTAL, listOf(FEET), listOf(ABDUCTORS), null,
        "Stand on one leg and keep the balance. The time is that of one side.",
        "Auf einem Bein stehen und das Gleichgewicht halten. Die Zeit gilt für eine Seite.",
        category = MOBILITY,
    ),
    builtin(
        "y-balance", "Y-balance reach", "Y-Balance", REPS, TOTAL, listOf(QUADRICEPS), listOf(ABDUCTORS, GLUTES, FEET), null,
        "Stand on one leg and reach with the other foot as far as possible to the front and diagonally back.",
        "Auf einem Bein stehen und mit dem anderen Fuß so weit wie möglich nach vorne und schräg nach hinten reichen.",
        variantOf = "single-leg-stand",
        category = MOBILITY,
    ),
    builtin(
        "rowing-machine", "Rowing machine", "Rudergerät", DISTANCE_TIME, TOTAL, emptyList(), emptyList(), "rowing machine",
        "Push with the legs first, then lean back slightly and pull the handle to the lower ribs; return in reverse order. Enter distance and time from the display.",
        "Zuerst mit den Beinen drücken, dann leicht zurücklehnen und den Griff zu den unteren Rippen ziehen; in umgekehrter Reihenfolge zurück. Strecke und Zeit von der Anzeige eintragen.",
        category = ENDURANCE,
    ),
    builtin(
        "elliptical", "Elliptical trainer", "Crosstrainer", TIME, TOTAL, emptyList(), emptyList(), "machine",
        "Continuous movement on the elliptical trainer, as a warm-up or endurance block within a training.",
        "Gleichmäßige Bewegung auf dem Crosstrainer, als Aufwärmen oder Ausdauerblock im Training.",
        category = ENDURANCE,
    ),
    builtin(
        "ski-ergometer", "Ski ergometer", "Skiergometer", TIME, TOTAL, emptyList(), emptyList(), "machine",
        "Pull both handles down from above the head and use the trunk, as in double poling on skis.",
        "Beide Griffe von oben nach unten ziehen und den Rumpf einsetzen, wie beim Doppelstockschub.",
        category = ENDURANCE,
    ),
    builtin(
        "stair-climber", "Stair climbing", "Treppensteigen", TIME, TOTAL, emptyList(), emptyList(), "machine",
        "Climb at an even pace on the machine or on real stairs.",
        "Gleichmäßig auf dem Gerät oder einer echten Treppe steigen.",
        category = ENDURANCE,
    ),
    builtin(
        "backward-treadmill-walk", "Backward treadmill walk", "Rückwärtsgehen auf dem Laufband", TIME, TOTAL, emptyList(), emptyList(), "treadmill",
        "Walk backwards on the treadmill, flat or uphill. Start slowly.",
        "Rückwärts auf dem Laufband gehen, eben oder bergauf. Langsam beginnen.",
        category = ENDURANCE,
    ),
    builtin(
        "curved-treadmill-walk", "Curved treadmill walk", "Gehen auf dem Bogenlaufband", TIME, TOTAL, emptyList(), emptyList(), "treadmill",
        "Walk on a curved treadmill that your steps drive.",
        "Auf einem gebogenen Laufband gehen, das die eigenen Schritte antreiben.",
        category = ENDURANCE,
    ),
    builtin(
        "hula-hoop", "Hula hoop", "Hula-Hoop", TIME, TOTAL, emptyList(), emptyList(), "hoop",
        "Keep the hoop turning around the waist.",
        "Den Reifen um die Taille kreisen lassen.",
        category = ENDURANCE,
    ),
    builtin(
        "sauna", "Sauna", "Sauna", TIME, TOTAL, emptyList(), emptyList(), null,
        "One round in the sauna. It does not count as training.",
        "Ein Saunagang. Er zählt nicht als Training.",
        category = WELLNESS,
    ),
    builtin(
        "turkish-get-up", "Turkish get-up", "Turkish Get-up", WEIGHT_REPS, TOTAL, listOf(ABS, OBLIQUES), listOf(FRONT_DELTS, GLUTES, QUADRICEPS), "kettlebell",
        "Hold a weight above you with a straight arm while you move from lying to standing and back.",
        "Ein Gewicht mit gestrecktem Arm über sich halten und dabei vom Liegen in den Stand und zurück kommen.",
    ),
    builtin(
        "power-clean", "Power clean", "Umsetzen", WEIGHT_REPS, TOTAL, listOf(GLUTES, HAMSTRINGS, QUADRICEPS), listOf(UPPER_BACK, LOWER_BACK, FOREARMS), "barbell",
        "Pull the bar explosively from the floor and catch it on the shoulders in a slight squat.",
        "Die Stange explosiv vom Boden ziehen und in leichter Hocke auf den Schultern abfangen.",
    ),
    builtin(
        "clean-and-jerk", "Clean and jerk", "Umsetzen und Stoßen", WEIGHT_REPS, TOTAL, listOf(GLUTES, QUADRICEPS, HAMSTRINGS), listOf(UPPER_BACK, FRONT_DELTS, TRICEPS, LOWER_BACK), "barbell",
        "Clean the bar to the shoulders, then drive it overhead with the legs and catch it with straight arms.",
        "Die Stange auf die Schultern umsetzen, dann aus den Beinen über den Kopf stoßen und mit gestreckten Armen abfangen.",
        variantOf = "power-clean",
    ),
    builtin(
        "snatch", "Snatch", "Reißen", WEIGHT_REPS, TOTAL, listOf(GLUTES, QUADRICEPS, HAMSTRINGS), listOf(UPPER_BACK, SIDE_DELTS, LOWER_BACK), "barbell",
        "Pull the bar from the floor to above the head in one movement and catch it with straight arms.",
        "Die Stange in einer Bewegung vom Boden über den Kopf ziehen und mit gestreckten Armen abfangen.",
        variantOf = "power-clean",
    ),
    builtin(
        "thruster", "Thruster", "Thruster", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES, FRONT_DELTS), listOf(TRICEPS, ABS), "barbell",
        "Front squat that goes straight into a press over the head.",
        "Frontkniebeuge, die ohne Pause ins Drücken über den Kopf übergeht.",
        variantOf = "power-clean",
    ),
    builtin(
        "wall-ball", "Wall ball", "Wall Ball", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(FRONT_DELTS, TRICEPS), "medicine ball",
        "Squat with the ball at the chest, stand up and throw it against a target on the wall. Catch it in the next squat.",
        "Mit dem Ball vor der Brust in die Hocke gehen, aufstehen und ihn an ein Ziel an der Wand werfen. In der nächsten Hocke fangen.",
        variantOf = "power-clean",
    ),
    builtin(
        "burpee", "Burpee", "Burpee", REPS, TOTAL, listOf(QUADRICEPS, CHEST), listOf(FRONT_DELTS, TRICEPS, ABS, GLUTES), null,
        "From standing go down to a push-up position, back to the feet and jump up.",
        "Aus dem Stand in die Liegestützposition gehen, zurück auf die Füße kommen und hochspringen.",
    ),
)

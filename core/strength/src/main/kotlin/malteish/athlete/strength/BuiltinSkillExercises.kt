package malteish.athlete.strength

import malteish.athlete.plan.MeasurementProfile.ATTEMPTS_TIME
import malteish.athlete.plan.MeasurementProfile.BODYWEIGHT_REPS
import malteish.athlete.plan.MeasurementProfile.TIME
import malteish.athlete.strength.ExerciseCategory.SKILL
import malteish.athlete.strength.LoadConvention.TOTAL
import malteish.athlete.strength.Muscle.ABDUCTORS
import malteish.athlete.strength.Muscle.ABS
import malteish.athlete.strength.Muscle.BICEPS
import malteish.athlete.strength.Muscle.CHEST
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

/** Skills and their preparation (see [SkillPath]). */
internal val skillExercises: List<Exercise> = listOf(
    builtin(
        "wall-handstand", "Back-to-wall handstand", "Handstand an der Wand, Rücken zur Wand", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(UPPER_BACK, TRICEPS, ABS), "wall",
        "Kick up with the back to the wall and rest the heels against it. Take them off briefly to practise balance.",
        "Mit dem Rücken zur Wand aufschwingen und die Fersen anlehnen. Für die Balance die Fersen kurz lösen.",
        category = SKILL,
    ),
    builtin(
        "handstand-push-up", "Wall handstand push-up", "Handstand-Liegestütz an der Wand", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(TRICEPS, UPPER_BACK, ABS), "wall",
        "In a handstand against the wall, lower the head to the floor and push up again.",
        "Im Handstand an der Wand den Kopf zum Boden senken und wieder hochdrücken.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "frog-stand-to-handstand", "Frog stand to handstand", "Frogstand zu Handstand", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(TRICEPS, ABS, CHEST), null,
        "From the frog stand, lift the hips and stretch into the handstand. Enter the support of a band as a negative load.",
        "Aus dem Frogstand die Hüfte heben und in den Handstand strecken. Die Hilfe eines Bands als negative Last eintragen.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "l-sit-to-handstand", "L-sit to handstand", "L-Sitz zu Handstand", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS, ABS), listOf(TRICEPS, UPPER_BACK, HIP_FLEXORS), "parallel bars",
        "From the L-sit on bars, lift the hips, bring the legs through and press into the handstand.",
        "Aus dem L-Sitz am Barren die Hüfte heben, die Beine durchführen und in den Handstand drücken.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "frog-stand", "Frog stand hold", "Frogstand halten (Krähe)", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(TRICEPS, ABS), null,
        "Squat with the hands on the floor and the knees against the upper arms. Lean forward until the feet leave the floor and hold.",
        "In der Hocke die Hände aufsetzen, die Knie an die Oberarme. Nach vorne lehnen, bis die Füße abheben, und halten.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "chest-to-wall-handstand", "Chest-to-wall handstand", "Handstand an der Wand, Bauch zur Wand", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(UPPER_BACK, TRICEPS, ABS), "wall",
        "Walk the feet up the wall until the chest faces it and only the toes touch. Hold a straight line.",
        "Mit den Füßen die Wand hochgehen, bis die Brust zur Wand zeigt und nur die Zehen sie berühren. Eine gerade Linie halten.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "freestanding-handstand", "Freestanding handstand", "Handstand frei", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(UPPER_BACK, TRICEPS, ABS, FOREARMS), null,
        "Kick up without a wall and balance with the fingers. Learn how to come down safely first.",
        "Ohne Wand aufschwingen und mit den Fingern balancieren. Vorher sicheres Abrollen oder Absteigen lernen.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "press-to-handstand", "Straddle press to handstand", "Handstand aus der Grätsche gedrückt", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS, ABS), listOf(HIP_FLEXORS, UPPER_BACK, TRICEPS), null,
        "Lean forward with the legs apart, lift them without a jump and close them in the handstand.",
        "Mit gegrätschten Beinen nach vorne lehnen, sie ohne Sprung heben und im Handstand schließen.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "freestanding-handstand-push-up", "Freestanding handstand push-up", "Handstand-Liegestütz frei", BODYWEIGHT_REPS, TOTAL, listOf(FRONT_DELTS), listOf(TRICEPS, UPPER_BACK, ABS), null,
        "Handstand push-up without a wall. Lean slightly forward while lowering.",
        "Handstand-Liegestütz ohne Wand. Beim Senken leicht nach vorne lehnen.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "one-arm-handstand", "One-arm handstand", "Einarmiger Handstand", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS, OBLIQUES), listOf(UPPER_BACK, TRICEPS), null,
        "From a stable handstand with the legs apart, shift the weight onto one hand.",
        "Aus dem stabilen Handstand mit gegrätschten Beinen das Gewicht auf eine Hand verlagern.",
        variantOf = "wall-handstand",
        category = SKILL,
    ),
    builtin(
        "muscle-up", "Bar muscle-up", "Muscle-up an der Stange", BODYWEIGHT_REPS, TOTAL, listOf(LATS, TRICEPS), listOf(CHEST, UPPER_BACK, BICEPS, FOREARMS, ABS), "pull-up bar",
        "Pull explosively, bring the chest over the bar and push up to straight arms.",
        "Kraftvoll ziehen, die Brust über die Stange bringen und in den gestreckten Stütz drücken.",
        category = SKILL,
    ),
    builtin(
        "band-assisted-muscle-up", "Band-assisted muscle-up", "Muscle-up mit Band", BODYWEIGHT_REPS, TOTAL, listOf(LATS, TRICEPS), listOf(CHEST, UPPER_BACK, BICEPS, FOREARMS, ABS), "band",
        "Muscle-up with a band that takes part of the weight. Enter the support as a negative load if you know it.",
        "Muscle-up mit einem Band, das einen Teil des Gewichts trägt. Die Hilfe als negative Last eintragen, falls bekannt.",
        variantOf = "muscle-up",
        category = SKILL,
    ),
    builtin(
        "ring-muscle-up", "Ring muscle-up", "Muscle-up an Ringen", BODYWEIGHT_REPS, TOTAL, listOf(LATS, TRICEPS), listOf(CHEST, UPPER_BACK, BICEPS, FOREARMS, ABS), "rings",
        "Pull with a false grip, bring the chest between the rings and push up to a stable support.",
        "Mit False Grip ziehen, die Brust zwischen die Ringe bringen und in den stabilen Stütz drücken.",
        variantOf = "muscle-up",
        category = SKILL,
    ),
    builtin(
        "horn-grip-muscle-up", "Horn-grip muscle-up", "Muscle-up an Hörnchen", BODYWEIGHT_REPS, TOTAL, listOf(LATS, TRICEPS), listOf(CHEST, UPPER_BACK, BICEPS, FOREARMS, ABS), "horn grips",
        "Do a muscle-up on the short grips that stick out from a pull-up station. Keep the wrists straight, they bend back easily here.",
        "Muscle-up an den kurzen, abstehenden Griffen einer Klimmzugstation. Die Handgelenke gerade halten, sie knicken hier leicht ab.",
        variantOf = "muscle-up",
        category = SKILL,
    ),
    builtin(
        "dragon-flag", "Dragon flag", "Dragon Flag", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS, LATS, GLUTES), "bench",
        "Hold on behind the head. Lower the straight body in one line, resting only on the shoulders, and pull it back up.",
        "Hinter dem Kopf festhalten. Den gestreckten Körper in einer Linie nur auf den Schultern liegend senken und wieder hochziehen.",
        category = SKILL,
    ),
    builtin(
        "tuck-dragon-flag", "Tuck dragon flag", "Dragon Flag gehockt", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS, LATS), "bench",
        "Hold on behind the head. Lower the body with tucked knees, resting only on the shoulders, and pull it back up.",
        "Hinter dem Kopf festhalten. Den Körper mit angezogenen Knien nur auf den Schultern liegend senken und wieder hochziehen.",
        variantOf = "dragon-flag",
        category = SKILL,
    ),
    builtin(
        "one-leg-dragon-flag", "One-leg dragon flag", "Dragon Flag, ein Bein angewinkelt", BODYWEIGHT_REPS, TOTAL, listOf(ABS), listOf(HIP_FLEXORS, LATS, GLUTES), "bench",
        "Dragon flag with one leg straight and one bent.",
        "Dragon Flag mit einem gestreckten und einem angewinkelten Bein.",
        variantOf = "dragon-flag",
        category = SKILL,
    ),
    builtin(
        "tuck-planche", "Tuck planche", "Planche gehockt", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(CHEST, ABS, BICEPS), null,
        "Straight arms, knees against the chest. Lean forward until the feet leave the floor and hold.",
        "Arme gestreckt, Knie an der Brust. Nach vorne lehnen, bis die Füße abheben, und halten.",
        category = SKILL,
    ),
    builtin(
        "advanced-tuck-planche", "Advanced tuck planche", "Planche gehockt, Rücken flach", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(CHEST, ABS, BICEPS), null,
        "Tuck planche with a flat back and the hips at shoulder height.",
        "Gehockte Planche mit flachem Rücken und der Hüfte auf Schulterhöhe.",
        variantOf = "tuck-planche",
        category = SKILL,
    ),
    builtin(
        "straddle-planche", "Straddle planche", "Planche gegrätscht", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(CHEST, ABS, BICEPS, GLUTES), null,
        "Planche with straight legs apart. The body is horizontal.",
        "Planche mit gestreckten, gegrätschten Beinen. Der Körper ist waagerecht.",
        variantOf = "tuck-planche",
        category = SKILL,
    ),
    builtin(
        "full-planche", "Full planche", "Planche", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS), listOf(CHEST, ABS, BICEPS, GLUTES), null,
        "Hold the straight body horizontally on straight arms, legs together.",
        "Den gestreckten Körper mit geschlossenen Beinen auf gestreckten Armen waagerecht halten.",
        variantOf = "tuck-planche",
        category = SKILL,
    ),
    builtin(
        "elbow-lever", "Elbow lever", "Ellenbogenwaage", ATTEMPTS_TIME, TOTAL, listOf(ABS), listOf(LOWER_BACK, GLUTES, BICEPS), null,
        "Rest the body on one or both elbows beside the navel and hold it horizontally.",
        "Den Körper neben dem Nabel auf einem oder beiden Ellenbogen auflegen und waagerecht halten.",
        variantOf = "tuck-planche",
        category = SKILL,
    ),
    builtin(
        "tuck-front-lever", "Tuck front lever", "Front Lever gehockt", ATTEMPTS_TIME, TOTAL, listOf(LATS), listOf(ABS, UPPER_BACK), "pull-up bar",
        "Hang with straight arms, knees against the chest. Bring the back to the horizontal and hold.",
        "Mit gestreckten Armen hängen, Knie an der Brust. Den Rücken in die Waagerechte bringen und halten.",
        category = SKILL,
    ),
    builtin(
        "advanced-tuck-front-lever", "Advanced tuck front lever", "Front Lever gehockt, Rücken flach", ATTEMPTS_TIME, TOTAL, listOf(LATS), listOf(ABS, UPPER_BACK), "pull-up bar",
        "Tuck front lever with a flat back and the knees above the hips.",
        "Gehockter Front Lever mit flachem Rücken, die Knie stehen über der Hüfte.",
        variantOf = "tuck-front-lever",
        category = SKILL,
    ),
    builtin(
        "one-leg-front-lever", "One-leg front lever", "Front Lever, ein Bein gestreckt", ATTEMPTS_TIME, TOTAL, listOf(LATS), listOf(ABS, UPPER_BACK), "pull-up bar",
        "Front lever with one leg straight and one tucked.",
        "Front Lever mit einem gestreckten und einem angezogenen Bein.",
        variantOf = "tuck-front-lever",
        category = SKILL,
    ),
    builtin(
        "straddle-front-lever", "Straddle front lever", "Front Lever gegrätscht", ATTEMPTS_TIME, TOTAL, listOf(LATS), listOf(ABS, UPPER_BACK, GLUTES), "pull-up bar",
        "Front lever with straight legs apart.",
        "Front Lever mit gestreckten, gegrätschten Beinen.",
        variantOf = "tuck-front-lever",
        category = SKILL,
    ),
    builtin(
        "full-front-lever", "Full front lever", "Front Lever", ATTEMPTS_TIME, TOTAL, listOf(LATS, ABS), listOf(UPPER_BACK, GLUTES), "pull-up bar",
        "Hold the straight body horizontally below the bar, face up, with straight arms.",
        "Den gestreckten Körper mit gestreckten Armen waagerecht unter der Stange halten, Blick nach oben.",
        variantOf = "tuck-front-lever",
        category = SKILL,
    ),
    builtin(
        "tuck-back-lever", "Tuck back lever", "Back Lever gehockt", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS, CHEST), listOf(LATS, BICEPS, ABS), "rings",
        "From the inverted hang, lower face down with the knees tucked until the back is horizontal.",
        "Aus dem Sturzhang mit angezogenen Knien bäuchlings senken, bis der Rücken waagerecht ist.",
        category = SKILL,
    ),
    builtin(
        "skin-the-cat", "Skin the cat", "Skin the Cat", BODYWEIGHT_REPS, TOTAL, listOf(LATS, FRONT_DELTS), listOf(ABS, CHEST), "rings",
        "Hang, bring the legs up and through the arms, lower into the stretch and return the same way.",
        "Hängen, die Beine heben und zwischen den Armen durchführen, in die Dehnung senken und auf demselben Weg zurück.",
        variantOf = "tuck-back-lever",
        category = SKILL,
    ),
    builtin(
        "straddle-back-lever", "Straddle back lever", "Back Lever gegrätscht", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS, CHEST), listOf(LATS, BICEPS, ABS, LOWER_BACK), "rings",
        "Back lever with straight legs apart.",
        "Back Lever mit gestreckten, gegrätschten Beinen.",
        variantOf = "tuck-back-lever",
        category = SKILL,
    ),
    builtin(
        "full-back-lever", "Full back lever", "Back Lever", ATTEMPTS_TIME, TOTAL, listOf(FRONT_DELTS, CHEST), listOf(LATS, BICEPS, ABS, LOWER_BACK, GLUTES), "rings",
        "Hold the straight body horizontally below the rings or bar, face down, with straight arms.",
        "Den gestreckten Körper mit gestreckten Armen waagerecht unter Ringen oder Stange halten, Blick nach unten.",
        variantOf = "tuck-back-lever",
        category = SKILL,
    ),
    builtin(
        "l-sit", "L-sit", "L-Sitz", ATTEMPTS_TIME, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(TRICEPS, QUADRICEPS), "parallettes",
        "Support on straight arms and hold both straight legs horizontally in front.",
        "Auf gestreckten Armen stützen und beide gestreckten Beine waagerecht nach vorne halten.",
        category = SKILL,
    ),
    builtin(
        "tuck-l-sit", "Tuck L-sit", "L-Sitz gehockt", ATTEMPTS_TIME, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(TRICEPS), "parallettes",
        "Support on straight arms, knees pulled up, feet off the floor.",
        "Auf gestreckten Armen stützen, Knie angezogen, Füße in der Luft.",
        variantOf = "l-sit",
        category = SKILL,
    ),
    builtin(
        "one-leg-l-sit", "One-leg L-sit", "L-Sitz, ein Bein gestreckt", ATTEMPTS_TIME, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(TRICEPS, QUADRICEPS), "parallettes",
        "Support on straight arms with one leg stretched out horizontally and one tucked.",
        "Auf gestreckten Armen stützen, ein Bein waagerecht gestreckt, eines angezogen.",
        variantOf = "l-sit",
        category = SKILL,
    ),
    builtin(
        "v-sit", "V-sit", "V-Sitz", ATTEMPTS_TIME, TOTAL, listOf(ABS, HIP_FLEXORS), listOf(TRICEPS, QUADRICEPS), "parallettes",
        "L-sit with the legs raised well above the horizontal.",
        "L-Sitz mit deutlich über die Waagerechte gehobenen Beinen.",
        variantOf = "l-sit",
        category = SKILL,
    ),
    builtin(
        "human-flag", "Human flag", "Menschliche Flagge", ATTEMPTS_TIME, TOTAL, listOf(OBLIQUES, LATS), listOf(SIDE_DELTS, FRONT_DELTS, FOREARMS, ABDUCTORS), "vertical bar",
        "Hold the straight body horizontally to the side of a vertical bar.",
        "Den gestreckten Körper seitlich an einer senkrechten Stange waagerecht halten.",
        category = SKILL,
    ),
    builtin(
        "tuck-human-flag", "Tuck human flag", "Menschliche Flagge gehockt", ATTEMPTS_TIME, TOTAL, listOf(OBLIQUES, LATS), listOf(SIDE_DELTS, FRONT_DELTS, FOREARMS), "vertical bar",
        "Hold a vertical bar with one hand high and one low. Lift the body sideways with the knees tucked.",
        "Eine senkrechte Stange mit einer Hand oben und einer unten greifen. Den Körper mit angezogenen Knien seitlich anheben.",
        variantOf = "human-flag",
        category = SKILL,
    ),
    builtin(
        "straddle-human-flag", "Straddle human flag", "Menschliche Flagge gegrätscht", ATTEMPTS_TIME, TOTAL, listOf(OBLIQUES, LATS), listOf(SIDE_DELTS, FRONT_DELTS, FOREARMS, ABDUCTORS), "vertical bar",
        "Human flag with straight legs apart.",
        "Menschliche Flagge mit gestreckten, gegrätschten Beinen.",
        variantOf = "human-flag",
        category = SKILL,
    ),
    builtin(
        "bridge-hold", "Back bridge hold", "Brücke im Rückbeugen halten", ATTEMPTS_TIME, TOTAL, listOf(LOWER_BACK, GLUTES), listOf(FRONT_DELTS, HAMSTRINGS), null,
        "Hands and feet on the floor, belly up. Push the hips up, straighten the arms and hold the arch.",
        "Hände und Füße am Boden, Bauch nach oben. Die Hüfte hochdrücken, die Arme strecken und den Bogen halten.",
        category = SKILL,
    ),
    builtin(
        "ice-bath", "Ice bath", "Eisbaden", TIME, TOTAL, emptyList(), emptyList(), null,
        "Time in cold water. Get in slowly, never alone, and stop before you feel numb. It does not count as training.",
        "Zeit im kalten Wasser. Langsam hineingehen, nie allein, und aufhören, bevor es taub wird. Zählt nicht als Training.",
        category = SKILL,
    ),
)

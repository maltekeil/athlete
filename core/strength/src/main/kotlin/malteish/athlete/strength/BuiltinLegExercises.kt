package malteish.athlete.strength

import malteish.athlete.plan.MeasurementProfile.BODYWEIGHT_REPS
import malteish.athlete.plan.MeasurementProfile.DISTANCE_TIME
import malteish.athlete.plan.MeasurementProfile.DISTANCE_WEIGHT
import malteish.athlete.plan.MeasurementProfile.REPS
import malteish.athlete.plan.MeasurementProfile.TIME
import malteish.athlete.plan.MeasurementProfile.WEIGHT_REPS
import malteish.athlete.strength.ExerciseCategory.MOBILITY
import malteish.athlete.strength.ExerciseCategory.SKILL
import malteish.athlete.strength.LoadConvention.PER_SIDE
import malteish.athlete.strength.LoadConvention.TOTAL
import malteish.athlete.strength.Muscle.ABDUCTORS
import malteish.athlete.strength.Muscle.ABS
import malteish.athlete.strength.Muscle.ADDUCTORS
import malteish.athlete.strength.Muscle.CALVES
import malteish.athlete.strength.Muscle.FEET
import malteish.athlete.strength.Muscle.FOREARMS
import malteish.athlete.strength.Muscle.GLUTES
import malteish.athlete.strength.Muscle.HAMSTRINGS
import malteish.athlete.strength.Muscle.HIP_FLEXORS
import malteish.athlete.strength.Muscle.LATS
import malteish.athlete.strength.Muscle.LOWER_BACK
import malteish.athlete.strength.Muscle.OBLIQUES
import malteish.athlete.strength.Muscle.QUADRICEPS
import malteish.athlete.strength.Muscle.SHINS
import malteish.athlete.strength.Muscle.SIDE_DELTS
import malteish.athlete.strength.Muscle.UPPER_BACK

/** Exercises for legs and hips. */
internal val legExercises: List<Exercise> = listOf(
    builtin(
        "squat", "Back squat", "Kniebeuge mit Langhantel", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS, LOWER_BACK), "barbell",
        "Bar on the upper back, feet about shoulder width apart. Bend hips and knees together and sit down between your heels, knees following the toes. Keep the whole foot on the floor and stand up the same way.",
        "Stange auf dem oberen Rücken, Füße etwa schulterbreit. Hüfte und Knie gleichzeitig beugen und zwischen die Fersen absetzen, die Knie zeigen in Richtung der Zehen. Der ganze Fuß bleibt am Boden; auf demselben Weg aufstehen.",
    ),
    builtin(
        "front-squat", "Front squat", "Frontkniebeuge", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, ABS, UPPER_BACK), "barbell",
        "Bar rests on the front of the shoulders, elbows high. Squat down with the upper body upright and stand up again without letting the elbows drop.",
        "Die Stange liegt vorne auf den Schultern, Ellbogen hoch. Mit aufrechtem Oberkörper in die Hocke gehen und wieder aufstehen, ohne dass die Ellbogen absinken.",
        variantOf = "squat",
    ),
    builtin(
        "goblet-squat", "Goblet squat", "Goblet-Kniebeuge", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, ABS), "dumbbell or kettlebell",
        "Hold one weight in front of the chest with both hands. Squat down between your knees, chest up, then stand up.",
        "Ein Gewicht mit beiden Händen vor der Brust halten. Zwischen die Knie in die Hocke gehen, Brust aufrecht, dann aufstehen.",
        variantOf = "squat",
    ),
    builtin(
        "zercher-squat", "Zercher squat", "Zercher-Kniebeuge", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ABS, UPPER_BACK, ADDUCTORS), "barbell",
        "Hold the bar in the crook of the elbows close to the body. Squat down with the trunk upright and stand up again.",
        "Die Stange liegt in den Ellenbeugen nah am Körper. Mit aufrechtem Rumpf in die Hocke gehen und wieder aufstehen.",
        variantOf = "squat",
    ),
    builtin(
        "pistol-squat", "Pistol squat", "Pistol Squat", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ABDUCTORS, ADDUCTORS), null,
        "Stand on one leg with the other stretched out in front. Squat down as far as you can control and stand up on the same leg.",
        "Auf einem Bein stehen, das andere nach vorne strecken. So tief wie kontrolliert möglich in die Hocke gehen und auf demselben Bein aufstehen.",
        variantOf = "squat",
        category = SKILL,
    ),
    builtin(
        "sissy-squat", "Sissy squat", "Sissy Squat", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS), listOf(HIP_FLEXORS), null,
        "Rise onto the toes, push the knees forward and lean back so that thighs and trunk stay in one line. Straighten the knees to come back up.",
        "Auf die Zehenspitzen gehen, die Knie nach vorne schieben und zurücklehnen, sodass Oberschenkel und Rumpf eine Linie bilden. Über das Strecken der Knie zurückkommen.",
        variantOf = "squat",
    ),
    builtin(
        "bodyweight-squat", "Bodyweight squat", "Kniebeuge ohne Gewicht", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS), null,
        "Feet about shoulder width apart. Sit down between the heels and stand up again, the whole foot stays on the floor.",
        "Füße etwa schulterbreit. Zwischen die Fersen absetzen und wieder aufstehen, der ganze Fuß bleibt am Boden.",
        variantOf = "squat",
    ),
    builtin(
        "smith-squat", "Smith machine squat", "Kniebeuge an der Multipresse", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS), "Smith machine",
        "Bar on the upper back, feet slightly in front of the bar. Squat down and stand up along the guided track.",
        "Stange auf dem oberen Rücken, Füße etwas vor der Stange. Entlang der Führung in die Hocke gehen und aufstehen.",
        variantOf = "squat",
    ),
    builtin(
        "hack-squat", "Hack squat machine", "Hackenschmidt-Kniebeuge", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS), listOf(GLUTES, ADDUCTORS), "machine",
        "Back against the pad, shoulders under the supports. Lower the sled by bending the knees and push it back up.",
        "Rücken an das Polster, Schultern unter die Stützen. Den Schlitten durch Beugen der Knie absenken und wieder hochdrücken.",
        variantOf = "squat",
    ),
    builtin(
        "box-squat", "Box squat", "Kniebeuge auf die Box", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(HAMSTRINGS, ADDUCTORS, LOWER_BACK), "barbell",
        "Squat back onto a box, stay tight while sitting briefly and stand up again.",
        "Nach hinten auf eine Box absetzen, kurz unter Spannung sitzen und wieder aufstehen.",
        variantOf = "squat",
    ),
    builtin(
        "overhead-squat", "Overhead squat", "Überkopfkniebeuge", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(SIDE_DELTS, UPPER_BACK, ABS, ADDUCTORS), "barbell",
        "Hold the bar above the head with a wide grip and locked arms. Squat down and stand up with the bar over the middle of the foot.",
        "Die Stange breit gegriffen mit gestreckten Armen über dem Kopf halten. In die Hocke gehen und aufstehen, die Stange bleibt über der Fußmitte.",
        variantOf = "squat",
    ),
    builtin(
        "belt-squat", "Belt squat", "Gürtelkniebeuge", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS), "machine",
        "The load hangs from a belt around the hips. Squat down and stand up with a relaxed upper body.",
        "Das Gewicht hängt an einem Gürtel um die Hüfte. Mit entlastetem Oberkörper in die Hocke gehen und aufstehen.",
        variantOf = "squat",
    ),
    builtin(
        "shrimp-squat", "Shrimp squat", "Shrimp Squat", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ABDUCTORS, ADDUCTORS), null,
        "Stand on one leg and hold the other foot behind you. Lower the back knee to the floor and stand up again.",
        "Auf einem Bein stehen und den anderen Fuß hinter dem Körper halten. Das hintere Knie zum Boden senken und wieder aufstehen.",
        variantOf = "squat",
        category = SKILL,
    ),
    builtin(
        "dragon-squat", "Dragon squat", "Dragon Squat", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ABDUCTORS, ADDUCTORS), null,
        "Squat on one leg while the other leg passes behind it and stretches out to the side. Stand up without setting it down.",
        "Auf einem Bein in die Hocke gehen, das andere führt hinter dem Standbein zur Seite. Ohne Absetzen aufstehen.",
        variantOf = "squat",
        category = SKILL,
    ),
    builtin(
        "leg-press", "Leg press", "Beinpresse", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS), "leg press machine",
        "Feet about hip width on the platform. Lower it by bending the knees as far as the lower back stays on the seat, then press it away without locking the knees hard.",
        "Füße etwa hüftbreit auf der Platte. Durch Beugen der Knie absenken, so weit der untere Rücken am Polster bleibt, dann wegdrücken, ohne die Knie hart durchzustrecken.",
    ),
    builtin(
        "single-leg-press", "Single-leg press", "Beinpresse einbeinig", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS), "machine",
        "One foot on the plate. Lower the load until the knee is well bent and press it up again. The load is what one leg moves.",
        "Ein Fuß auf der Platte. Das Gewicht senken, bis das Knie gut gebeugt ist, und wieder hochdrücken. Die Last ist die eines Beins.",
        variantOf = "leg-press",
    ),
    builtin(
        "leg-extension", "Leg extension", "Beinstrecker", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS), emptyList(), "machine",
        "Sit with the pad on the lower shins. Straighten the knees and lower the weight slowly.",
        "Sitzend, das Polster liegt unten am Schienbein. Die Knie strecken und das Gewicht langsam senken.",
    ),
    builtin(
        "single-leg-extension", "Single-leg extension", "Beinstrecker einbeinig", WEIGHT_REPS, TOTAL, listOf(QUADRICEPS), emptyList(), "machine",
        "Leg extension with one leg at a time. The load is what one leg moves.",
        "Beinstrecken mit einem Bein nach dem anderen. Die Last ist die eines Beins.",
        variantOf = "leg-extension",
    ),
    builtin(
        "reverse-nordic-curl", "Reverse Nordic curl", "Reverse Nordic Curl", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS), listOf(HIP_FLEXORS), null,
        "Kneel upright and lean back from the knees with straight hips. Pull yourself up again with the front of the thighs.",
        "Aufrecht knien und mit gestreckter Hüfte aus den Knien nach hinten lehnen. Mit den vorderen Oberschenkeln wieder aufrichten.",
        variantOf = "leg-extension",
    ),
    builtin(
        "walking-lunge", "Walking lunge", "Ausfallschritt gehend", WEIGHT_REPS, PER_SIDE, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS, ABS), "dumbbells",
        "Step forward and lower the back knee towards the floor, then bring the back foot through into the next step. Count steps per leg; the load is that of one dumbbell.",
        "Einen Schritt nach vorne machen und das hintere Knie Richtung Boden senken, dann den hinteren Fuß in den nächsten Schritt durchziehen. Schritte je Bein zählen; die Last ist die einer Hantel.",
    ),
    builtin(
        "bulgarian-split-squat", "Bulgarian split squat", "Bulgarische Kniebeuge", WEIGHT_REPS, PER_SIDE, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS, ABDUCTORS), "dumbbells, bench",
        "Rear foot on a bench behind you. Lower the back knee towards the floor and push up through the front foot. Count repetitions per leg; the load is that of one dumbbell.",
        "Hinterer Fuß auf einer Bank hinter dir. Das hintere Knie Richtung Boden senken und über den vorderen Fuß hochdrücken. Wiederholungen je Bein zählen; die Last ist die einer Hantel.",
        variantOf = "walking-lunge",
    ),
    builtin(
        "split-squat", "Split squat", "Split Squat", WEIGHT_REPS, PER_SIDE, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS), "dumbbells",
        "One foot in front, one behind, both stay in place. Lower the back knee towards the floor and stand up again.",
        "Ein Fuß vorne, einer hinten, beide bleiben stehen. Das hintere Knie Richtung Boden senken und wieder aufstehen.",
        variantOf = "walking-lunge",
    ),
    builtin(
        "reverse-lunge", "Reverse lunge", "Ausfallschritt rückwärts", WEIGHT_REPS, PER_SIDE, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, HAMSTRINGS), "dumbbells",
        "Step back, lower the back knee towards the floor and return to standing.",
        "Einen Schritt zurück machen, das hintere Knie Richtung Boden senken und in den Stand zurückkehren.",
        variantOf = "walking-lunge",
    ),
    builtin(
        "cossack-squat", "Cossack squat", "Cossack Squat", BODYWEIGHT_REPS, TOTAL, listOf(ADDUCTORS, QUADRICEPS), listOf(GLUTES, ABDUCTORS), null,
        "Wide stance. Shift onto one leg and squat down while the other leg stays straight, then change sides.",
        "Breiter Stand. Das Gewicht auf ein Bein verlagern und tief gehen, das andere bleibt gestreckt, dann die Seite wechseln.",
        variantOf = "walking-lunge",
    ),
    builtin(
        "lateral-lunge", "Lateral lunge", "Ausfallschritt seitlich", WEIGHT_REPS, PER_SIDE, listOf(QUADRICEPS, GLUTES), listOf(ADDUCTORS, ABDUCTORS), "dumbbells",
        "Take a wide step to the side, bend that knee and push back to standing.",
        "Einen weiten Schritt zur Seite machen, dieses Knie beugen und in den Stand zurückdrücken.",
        variantOf = "walking-lunge",
    ),
    builtin(
        "step-up", "Step-up", "Aufsteiger", WEIGHT_REPS, PER_SIDE, listOf(QUADRICEPS, GLUTES), listOf(HAMSTRINGS, CALVES), "box, dumbbells",
        "Put one foot on a box and step up until you stand on it, then step down with control. Count repetitions per leg; the load is that of one dumbbell.",
        "Einen Fuß auf eine Kiste stellen und hinaufsteigen, bis du darauf stehst, dann kontrolliert absteigen. Wiederholungen je Bein zählen; die Last ist die einer Hantel.",
    ),
    builtin(
        "forward-step-down", "Forward step-down", "Absteigen vorwärts von der Stufe", BODYWEIGHT_REPS, TOTAL, listOf(QUADRICEPS), listOf(GLUTES, ABDUCTORS, CALVES), "step",
        "Stand on a step on one leg. Bend that knee until the other heel touches the floor in front, then straighten it again.",
        "Auf einem Bein auf einer Stufe stehen. Das Knie beugen, bis die andere Ferse vorne den Boden berührt, und wieder strecken.",
        variantOf = "step-up",
    ),
    builtin(
        "sled-push", "Sled push", "Schlitten schieben", DISTANCE_WEIGHT, TOTAL, listOf(QUADRICEPS, GLUTES), listOf(CALVES), "sled",
        "Lean into the sled with straight arms and push it with short, powerful steps. The load is the added weight plus the sled if you know it; note which in the exercise note.",
        "Mit gestreckten Armen gegen den Schlitten lehnen und ihn mit kurzen, kräftigen Schritten schieben. Die Last ist das aufgelegte Gewicht, falls bekannt mit Schlitten; welches, steht in der Notiz.",
    ),
    builtin(
        "sled-pull", "Sled pull", "Schlitten ziehen", DISTANCE_WEIGHT, TOTAL, listOf(QUADRICEPS, HAMSTRINGS), listOf(GLUTES, LATS, FOREARMS), "sled",
        "Walk backwards or forwards and pull the sled behind or towards you with even steps.",
        "Mit gleichmäßigen Schritten gehen und den Schlitten zu sich oder hinter sich herziehen.",
        variantOf = "sled-push",
    ),
    builtin(
        "deadlift", "Deadlift", "Kreuzheben", WEIGHT_REPS, TOTAL, listOf(GLUTES, HAMSTRINGS, LOWER_BACK), listOf(QUADRICEPS, UPPER_BACK, LATS, FOREARMS, ADDUCTORS), "barbell",
        "Bar over the middle of the foot. Grip it just outside the legs, brace the trunk and push the floor away until you stand upright. Lower the bar along the legs to the floor.",
        "Stange über der Fußmitte. Knapp außerhalb der Beine greifen, Rumpf anspannen und den Boden wegdrücken, bis du aufrecht stehst. Die Stange an den Beinen entlang zum Boden absenken.",
    ),
    builtin(
        "romanian-deadlift", "Romanian deadlift", "Rumänisches Kreuzheben", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS, GLUTES), listOf(LOWER_BACK, FOREARMS), "barbell",
        "Start standing with the bar in your hands. Push the hips back with slightly bent knees and lower the bar along the thighs while the back stays long, then return to standing.",
        "Aufrecht mit der Stange in den Händen beginnen. Mit leicht gebeugten Knien die Hüfte nach hinten schieben und die Stange an den Oberschenkeln entlang senken, der Rücken bleibt lang; dann wieder aufrichten.",
        variantOf = "deadlift",
    ),
    builtin(
        "dumbbell-deadlift", "Dumbbell deadlift", "Kreuzheben mit Kurzhanteln", WEIGHT_REPS, TOTAL, listOf(GLUTES, HAMSTRINGS, LOWER_BACK), listOf(QUADRICEPS, FOREARMS), "dumbbells",
        "Dumbbells beside or in front of the legs. Stand up with a flat back and lower them again. The load is both dumbbells together.",
        "Kurzhanteln neben oder vor den Beinen. Mit geradem Rücken aufstehen und wieder absenken. Die Last ist die beider Hanteln zusammen.",
        variantOf = "deadlift",
    ),
    builtin(
        "single-leg-deadlift", "Single-leg dumbbell deadlift", "Kreuzheben einbeinig mit Kurzhantel", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS, GLUTES), listOf(ABDUCTORS, LOWER_BACK, FOREARMS), "dumbbell",
        "Stand on one leg with a dumbbell in the hand. Bend forward from the hip while the free leg moves back, then stand up again.",
        "Auf einem Bein stehen, eine Kurzhantel in der Hand. Aus der Hüfte vorbeugen, das freie Bein geht nach hinten, dann wieder aufrichten.",
        variantOf = "deadlift",
    ),
    builtin(
        "sumo-deadlift", "Sumo deadlift", "Sumo-Kreuzheben", WEIGHT_REPS, TOTAL, listOf(GLUTES, ADDUCTORS, QUADRICEPS), listOf(HAMSTRINGS, LOWER_BACK, UPPER_BACK, FOREARMS), "barbell",
        "Wide stance, hands between the knees. Push the floor away with an upright trunk and stand up with the bar.",
        "Breiter Stand, Hände zwischen den Knien. Mit aufrechtem Rumpf den Boden wegdrücken und mit der Stange aufstehen.",
        variantOf = "deadlift",
    ),
    builtin(
        "trap-bar-deadlift", "Trap bar deadlift", "Kreuzheben mit Trap-Bar", WEIGHT_REPS, TOTAL, listOf(GLUTES, QUADRICEPS, HAMSTRINGS), listOf(LOWER_BACK, UPPER_BACK, FOREARMS), "trap bar",
        "Stand inside the bar and hold the handles beside the body. Stand up by straightening knees and hips together.",
        "In der Stange stehen und die Griffe seitlich halten. Durch gleichzeitiges Strecken von Knien und Hüfte aufstehen.",
        variantOf = "deadlift",
    ),
    builtin(
        "dumbbell-romanian-deadlift", "Dumbbell Romanian deadlift", "Rumänisches Kreuzheben mit Kurzhanteln", WEIGHT_REPS, PER_SIDE, listOf(HAMSTRINGS, GLUTES), listOf(LOWER_BACK, FOREARMS), "dumbbells",
        "Slightly bent knees. Push the hips back, lower the dumbbells along the legs and stand up again.",
        "Knie leicht gebeugt. Die Hüfte nach hinten schieben, die Kurzhanteln an den Beinen senken und wieder aufrichten.",
        variantOf = "deadlift",
    ),
    builtin(
        "rack-pull", "Rack pull", "Kreuzheben von Ablagen", WEIGHT_REPS, TOTAL, listOf(LOWER_BACK, GLUTES), listOf(UPPER_BACK, HAMSTRINGS, FOREARMS), "barbell",
        "Deadlift from supports at about knee height. Stand up with a flat back.",
        "Kreuzheben von Ablagen etwa auf Kniehöhe. Mit geradem Rücken aufstehen.",
        variantOf = "deadlift",
    ),
    builtin(
        "good-morning", "Good morning", "Good Morning", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS, GLUTES, LOWER_BACK), listOf(ADDUCTORS), "barbell",
        "Bar on the upper back, knees slightly bent. Bend forward from the hips with a flat back and stand up again.",
        "Stange auf dem oberen Rücken, Knie leicht gebeugt. Mit geradem Rücken aus der Hüfte vorbeugen und wieder aufrichten.",
        variantOf = "deadlift",
    ),
    builtin(
        "back-extension", "Back extension", "Rückenstrecken", BODYWEIGHT_REPS, TOTAL, listOf(LOWER_BACK, GLUTES), listOf(HAMSTRINGS), "back extension bench",
        "Hips on the pad, heels fixed. Bend forward from the hips and raise the upper body until it is in line with the legs. Added load is optional.",
        "Hüfte auf dem Polster, Fersen fixiert. Aus der Hüfte nach vorne beugen und den Oberkörper heben, bis er mit den Beinen eine Linie bildet. Zusatzlast ist möglich.",
    ),
    builtin(
        "superman-hold", "Superman hold", "Superman", TIME, TOTAL, listOf(LOWER_BACK), listOf(GLUTES), null,
        "Lie on your front and lift arms, chest and legs off the floor. Hold the position.",
        "In Bauchlage Arme, Brust und Beine vom Boden heben. Die Position halten.",
        variantOf = "back-extension",
    ),
    builtin(
        "kettlebell-swing", "Kettlebell swing", "Kettlebell-Swing", WEIGHT_REPS, TOTAL, listOf(GLUTES, HAMSTRINGS), listOf(LOWER_BACK, ABS, FOREARMS), "kettlebell",
        "Swing the kettlebell back between the legs by pushing the hips back, then drive the hips forward so it floats up to about chest height. The arms only guide it.",
        "Die Kettlebell durch Zurückschieben der Hüfte zwischen die Beine schwingen, dann die Hüfte nach vorne bringen, sodass sie bis etwa Brusthöhe schwebt. Die Arme führen nur.",
    ),
    builtin(
        "leg-curl", "Leg curl", "Beinbeuger", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS), listOf(CALVES), "machine",
        "Pull the pad towards the seat by bending the knees and let it back slowly.",
        "Das Polster durch Beugen der Knie zum Gesäß ziehen und langsam zurücklassen.",
    ),
    builtin(
        "single-leg-curl", "Single-leg curl", "Beinbeuger einbeinig", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS), listOf(CALVES), "machine",
        "Leg curl with one leg at a time. The load is what one leg moves.",
        "Beinbeugen mit einem Bein nach dem anderen. Die Last ist die eines Beins.",
        variantOf = "leg-curl",
    ),
    builtin(
        "band-leg-curl", "Band leg curl", "Beinbeuger mit Band", REPS, TOTAL, listOf(HAMSTRINGS), listOf(CALVES), "band",
        "A band around the ankle pulls the leg straight. Bend the knee against it and return slowly.",
        "Ein Band am Knöchel zieht das Bein gerade. Das Knie dagegen beugen und langsam zurückkommen.",
        variantOf = "leg-curl",
    ),
    builtin(
        "nordic-curl", "Nordic curl", "Nordic Curl", BODYWEIGHT_REPS, TOTAL, listOf(HAMSTRINGS), listOf(GLUTES, CALVES), null,
        "Kneel with the feet held down. Lower the straight body forward as slowly as possible and pull or push yourself back up.",
        "Knien, die Füße sind fixiert. Den geraden Körper so langsam wie möglich nach vorne senken und wieder hochziehen oder hochdrücken.",
        variantOf = "leg-curl",
    ),
    builtin(
        "seated-leg-curl", "Seated leg curl", "Beinbeuger sitzend", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS), listOf(CALVES), "machine",
        "Sit with the thighs fixed. Pull the pad down by bending the knees and let it back slowly.",
        "Sitzend, die Oberschenkel sind fixiert. Das Polster durch Beugen der Knie nach unten ziehen und langsam zurücklassen.",
        variantOf = "leg-curl",
    ),
    builtin(
        "lying-leg-curl", "Lying leg curl", "Beinbeuger liegend", WEIGHT_REPS, TOTAL, listOf(HAMSTRINGS), listOf(CALVES), "machine",
        "Lie face down with the pad above the heels. Bend the knees and lower the weight slowly.",
        "Bäuchlings liegen, das Polster über den Fersen. Die Knie beugen und das Gewicht langsam senken.",
        variantOf = "leg-curl",
    ),
    builtin(
        "hip-thrust", "Hip thrust", "Hüftstrecken an der Bank", WEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS, ADDUCTORS), "barbell, bench",
        "Upper back against a bench, bar over the hips, feet flat on the floor. Lift the hips until the body is straight from shoulders to knees and lower them again.",
        "Oberer Rücken an einer Bank, Stange über der Hüfte, Füße flach am Boden. Die Hüfte heben, bis der Körper von den Schultern bis zu den Knien gerade ist, und wieder senken.",
    ),
    builtin(
        "single-leg-hip-thrust", "Single-leg hip thrust", "Hüftstrecken an der Bank einbeinig", WEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS, ABDUCTORS), "bench",
        "Upper back on a bench, one foot on the floor. Push the hips up and lower them again.",
        "Oberer Rücken auf einer Bank, ein Fuß am Boden. Die Hüfte hochdrücken und wieder senken.",
        variantOf = "hip-thrust",
    ),
    builtin(
        "machine-hip-thrust", "Hip thrust machine", "Hüftstrecken am Gerät", WEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS), "machine",
        "Pad across the hips. Push the hips up until the body is straight and lower the weight slowly.",
        "Das Polster liegt über der Hüfte. Die Hüfte hochdrücken, bis der Körper gerade ist, und langsam senken.",
        variantOf = "hip-thrust",
    ),
    builtin(
        "single-leg-glute-bridge", "Single-leg glute bridge", "Brücke einbeinig", BODYWEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS, ABDUCTORS), null,
        "Glute bridge with one foot on the floor, the other leg is held up.",
        "Brücke mit einem Fuß am Boden, das andere Bein bleibt in der Luft.",
        variantOf = "hip-thrust",
    ),
    builtin(
        "suspended-glute-bridge", "Suspended glute bridge", "Brücke mit Füßen in Schlingen", BODYWEIGHT_REPS, TOTAL, listOf(HAMSTRINGS, GLUTES), listOf(LOWER_BACK), "suspension trainer",
        "Lie on your back with the heels in the slings. Push the hips up and keep the slings still.",
        "Rückenlage, die Fersen in den Schlingen. Die Hüfte hochdrücken und die Schlingen ruhig halten.",
        variantOf = "hip-thrust",
    ),
    builtin(
        "cable-pull-through", "Cable pull-through", "Kabelzug durch die Beine", WEIGHT_REPS, TOTAL, listOf(GLUTES, HAMSTRINGS), listOf(LOWER_BACK), "cable",
        "Face away from the low pulley, rope between the legs. Bend from the hips and stand up by pushing them forward.",
        "Mit dem Rücken zum tiefen Kabelzug, das Seil zwischen den Beinen. Aus der Hüfte beugen und durch Vorschieben der Hüfte aufrichten.",
        variantOf = "hip-thrust",
    ),
    builtin(
        "glute-bridge", "Glute bridge", "Brücke", BODYWEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS), null,
        "Lie on your back with bent knees. Push the hips up until shoulders, hips and knees form a line.",
        "Rückenlage, Knie gebeugt. Die Hüfte hochdrücken, bis Schultern, Hüfte und Knie eine Linie bilden.",
        variantOf = "hip-thrust",
    ),
    builtin(
        "donkey-kick", "Donkey kick", "Donkey Kick", WEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS), "machine",
        "Push one leg back and up from the hip and return slowly. The trunk stays still.",
        "Ein Bein aus der Hüfte nach hinten oben drücken und langsam zurückführen. Der Rumpf bleibt ruhig.",
    ),
    builtin(
        "cable-glute-kickback", "Cable glute kickback", "Bein nach hinten am Kabelzug", WEIGHT_REPS, TOTAL, listOf(GLUTES), listOf(HAMSTRINGS), "cable",
        "Cuff on the ankle, facing the pulley. Move the straight leg back and return slowly.",
        "Manschette am Knöchel, Blick zum Kabelzug. Das gestreckte Bein nach hinten führen und langsam zurückkommen.",
        variantOf = "donkey-kick",
    ),
    builtin(
        "band-hip-abduction", "Band hip abduction", "Beinabspreizen mit Band", REPS, TOTAL, listOf(ABDUCTORS), listOf(GLUTES), "band",
        "Stand on one leg with a band around the legs. Move the free leg out to the side and return slowly.",
        "Auf einem Bein stehen, ein Band um die Beine. Das freie Bein zur Seite führen und langsam zurückkommen.",
    ),
    builtin(
        "monster-walk", "Monster walk", "Monster Walk", DISTANCE_TIME, TOTAL, listOf(ABDUCTORS), listOf(GLUTES), "band",
        "Band around the legs, knees slightly bent. Take wide diagonal steps and keep the band under tension.",
        "Band um die Beine, Knie leicht gebeugt. Weite schräge Schritte machen und das Band gespannt halten.",
        variantOf = "band-hip-abduction",
    ),
    builtin(
        "hip-abduction-machine", "Hip abduction machine", "Abduktion am Gerät", WEIGHT_REPS, TOTAL, listOf(ABDUCTORS), listOf(GLUTES), "machine",
        "Sit and push the knees apart against the pads, then return slowly.",
        "Sitzend die Knie gegen die Polster auseinanderdrücken und langsam zurückkommen.",
        variantOf = "band-hip-abduction",
    ),
    builtin(
        "side-lying-leg-raise", "Side-lying leg raise", "Beinheben in Seitlage", REPS, TOTAL, listOf(ABDUCTORS), listOf(GLUTES), null,
        "Lie on your side and raise the straight upper leg, then lower it slowly.",
        "In Seitlage das gestreckte obere Bein anheben und langsam senken.",
        variantOf = "band-hip-abduction",
    ),
    builtin(
        "hip-hike", "Hip hike", "Becken heben im Einbeinstand", REPS, TOTAL, listOf(ABDUCTORS), listOf(OBLIQUES), "step",
        "Stand on one leg on a step. Let the free side of the pelvis drop and lift it again with a straight knee.",
        "Auf einem Bein auf einer Stufe stehen. Das Becken auf der freien Seite absinken lassen und mit gestrecktem Knie wieder heben.",
    ),
    builtin(
        "hip-airplane", "Hip airplane", "Hip Airplane", REPS, TOTAL, listOf(ABDUCTORS, GLUTES), listOf(HAMSTRINGS, FEET), null,
        "Stand on one leg with the trunk bent forward. Turn the pelvis open and closed over the standing leg.",
        "Auf einem Bein stehen, den Rumpf nach vorne geneigt. Das Becken über dem Standbein auf- und zudrehen.",
        category = MOBILITY,
    ),
    builtin(
        "calf-raise", "Standing calf raise", "Wadenheben stehend", WEIGHT_REPS, TOTAL, listOf(CALVES), listOf(FEET), "step, optional weight",
        "Stand with the balls of the feet on a step. Lower the heels below the step and rise onto the toes as high as possible.",
        "Mit den Fußballen auf einer Stufe stehen. Die Fersen unter die Stufe senken und so hoch wie möglich auf die Zehen gehen.",
    ),
    builtin(
        "single-leg-calf-raise", "Single-leg calf raise", "Wadenheben einbeinig", WEIGHT_REPS, TOTAL, listOf(CALVES), listOf(FEET), null,
        "Stand on the ball of one foot. Rise as high as possible and lower the heel slowly.",
        "Auf dem Ballen eines Fußes stehen. So hoch wie möglich gehen und die Ferse langsam senken.",
        variantOf = "calf-raise",
    ),
    builtin(
        "calf-press", "Calf press", "Wadenpresse", WEIGHT_REPS, TOTAL, listOf(CALVES), emptyList(), "machine",
        "Press the plate away with the balls of the feet and let the heels come back slowly.",
        "Die Platte mit den Fußballen wegdrücken und die Fersen langsam zurückkommen lassen.",
        variantOf = "calf-raise",
    ),
    builtin(
        "seated-calf-raise", "Seated calf raise", "Wadenheben sitzend", WEIGHT_REPS, TOTAL, listOf(CALVES), emptyList(), "machine",
        "Sit with the load on the knees. Raise the heels as high as possible and lower them slowly.",
        "Sitzend, das Gewicht liegt auf den Knien. Die Fersen so hoch wie möglich heben und langsam senken.",
        variantOf = "calf-raise",
    ),
    builtin(
        "tibialis-raise", "Tibialis raise", "Zehenheben", BODYWEIGHT_REPS, TOTAL, listOf(SHINS), emptyList(), "wall",
        "Lean with your back against a wall, feet in front. Pull the toes up and lower them slowly.",
        "Mit dem Rücken an die Wand lehnen, Füße davor. Die Zehen hochziehen und langsam senken.",
    ),
    builtin(
        "hip-adduction-machine", "Hip adduction machine", "Adduktion am Gerät", WEIGHT_REPS, TOTAL, listOf(ADDUCTORS), emptyList(), "machine",
        "Sit and press the knees together against the pads, then return slowly.",
        "Sitzend die Knie gegen die Polster zusammendrücken und langsam zurückkommen.",
    ),
    builtin(
        "copenhagen-plank", "Copenhagen plank", "Copenhagen Plank", TIME, TOTAL, listOf(ADDUCTORS), listOf(OBLIQUES, ABDUCTORS), "bench",
        "Side plank with the upper leg on a bench. Hold the body straight with the inner thigh.",
        "Seitstütz, das obere Bein liegt auf einer Bank. Den Körper mit der Innenseite des Oberschenkels gerade halten.",
        variantOf = "hip-adduction-machine",
    ),
)

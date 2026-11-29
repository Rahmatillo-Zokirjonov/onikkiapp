package com.onikki.app.domain.ielts

import com.onikki.app.domain.ielts.QuestionType.CHOICE
import com.onikki.app.domain.ielts.QuestionType.GAP
import com.onikki.app.domain.ielts.QuestionType.MEANING

/** Built-in tests, one per part, for when there's no internet or no AI key. */
object IeltsBank {
    private fun l(s: Int, t: String) = ScriptLine(s, t)

    val PART1 = ListeningTest(
        part = 1, title = "Sports centre membership", level = "B1",
        voices = listOf(Voice("Receptionist", Accent.GB), Voice("Daniel", Accent.AU)),
        lines = listOf(
            l(0, "Good morning, Riverside Sports Centre. How can I help you?"),
            l(1, "Hi, I'd like to join the centre. Can I do that over the phone?"),
            l(0, "Of course. Could I have your full name, please?"),
            l(1, "It's Daniel Hartley. That's H-A-R-T-L-E-Y."),
            l(0, "Thank you. And your date of birth?"),
            l(1, "The fourteenth of March, nineteen ninety-eight."),
            l(0, "Lovely. What's your address?"),
            l(1, "Forty-two Mill Road. Oh sorry, no, it's twenty-four Mill Road."),
            l(0, "Twenty-four Mill Road. And a phone number?"),
            l(1, "Zero seven nine one two, five five three, eight four zero."),
            l(0, "Now, we have two options: the standard membership is thirty pounds a month, and the premium one is forty-five."),
            l(1, "What's the difference?"),
            l(0, "Premium includes the swimming pool and one free session with a personal trainer."),
            l(1, "I'll take the standard one for now. I mostly want to use the gym in the evenings."),
            l(0, "No problem. Please bring a photo when you come in, and we'll print your card on the spot."),
            l(1, "Great. I'll come in on Thursday after work.")
        ),
        questions = listOf(
            ListeningQuestion(GAP, "Surname: ___", listOf("Hartley"), wordLimit = 1, line = 3),
            ListeningQuestion(GAP, "Date of birth: ___ March 1998", listOf("14", "14th", "fourteenth"), wordLimit = 1, line = 5),
            ListeningQuestion(GAP, "Address: ___ Mill Road", listOf("24"), wordLimit = 1, line = 7),
            ListeningQuestion(GAP, "Standard membership costs £___ a month", listOf("30"), wordLimit = 1, line = 10),
            ListeningQuestion(CHOICE, "Premium membership also includes", listOf("B the pool and a trainer session"),
                options = listOf("A classes every evening", "B the pool and a trainer session", "C a free membership card"), line = 12),
            ListeningQuestion(GAP, "Daniel mainly wants to use the ___", listOf("gym"), wordLimit = 1, line = 13),
            ListeningQuestion(GAP, "He must bring a ___", listOf("photo", "photograph"), wordLimit = 1, line = 14),
            ListeningQuestion(MEANING, "Daniel will visit the centre on Thursday when he has ___ work.", listOf("finished", "left"), line = 15)
        )
    )

    val PART2 = ListeningTest(
        part = 2, title = "Old Town walking tour", level = "B1",
        voices = listOf(Voice("Priya", Accent.IN)),
        lines = listOf(
            l(0, "Welcome, everyone, to our walking tour of the Old Town. My name is Priya and I'll be your guide this afternoon."),
            l(0, "The tour lasts about two hours, and we'll stop for a short break at the market halfway through."),
            l(0, "We start here at the clock tower, which was built in seventeen eighty, although the clock itself was added much later."),
            l(0, "From here we walk down Bridge Street to the river. Please be careful, because the stones can be slippery after rain."),
            l(0, "Our second stop is the old library. It used to be a school, and it only became a library in the nineteen fifties."),
            l(0, "Inside, photography is allowed, but please don't use a flash, as it can damage the old books."),
            l(0, "After the library, we'll visit the market. You'll have twenty minutes there to buy a snack or a drink."),
            l(0, "The last stop is the castle gardens. Entry is normally eight pounds, but your ticket today already includes it."),
            l(0, "If anyone gets lost, the meeting point is the main gate of the gardens."),
            l(0, "And at the end, I'll recommend a few restaurants where you can try local dishes.")
        ),
        questions = listOf(
            ListeningQuestion(GAP, "The tour takes about ___ hours", listOf("2"), wordLimit = 1, line = 1),
            ListeningQuestion(GAP, "The clock tower was built in ___", listOf("1780"), wordLimit = 1, line = 2),
            ListeningQuestion(MEANING, "Walkers should take care on Bridge Street because the stones may be ___ when wet.", listOf("slippery"), line = 3),
            ListeningQuestion(CHOICE, "Before it was a library, the building was", listOf("B a school"),
                options = listOf("A a market", "B a school", "C a castle"), line = 4),
            ListeningQuestion(GAP, "In the library, visitors must not use a ___", listOf("flash"), wordLimit = 1, line = 5),
            ListeningQuestion(GAP, "Time at the market: ___ minutes", listOf("20"), wordLimit = 1, line = 6),
            ListeningQuestion(CHOICE, "Entry to the castle gardens today", listOf("C is already paid"),
                options = listOf("A costs eight pounds", "B is free for children only", "C is already paid"), line = 7),
            ListeningQuestion(GAP, "Meeting point if lost: the main ___ of the gardens", listOf("gate"), wordLimit = 1, line = 8)
        )
    )

    val PART3 = ListeningTest(
        part = 3, title = "Planning a survey project", level = "B2",
        voices = listOf(Voice("Dr Evans", Accent.GB), Voice("Mia", Accent.US), Voice("Tom", Accent.AU)),
        lines = listOf(
            l(0, "So, Mia and Tom, how is your project on students' sleeping habits going?"),
            l(1, "Quite well, I think. We've written the questionnaire, and we're planning to collect about a hundred responses."),
            l(2, "Actually, we decided on a hundred and fifty, because some people never finish online surveys."),
            l(0, "Sensible. How are you going to reach students?"),
            l(1, "Mainly through the university app. Posters didn't work last year, apparently."),
            l(0, "And have you thought about the questions themselves? Some of them seemed rather long."),
            l(2, "Yes, we've cut them down. The first draft took fifteen minutes; now it takes about six."),
            l(0, "Good. One weakness I noticed is that you only ask about weekdays."),
            l(1, "That's true. We'll add a section on weekends, since many students sleep much later then."),
            l(0, "Who is doing the data analysis?"),
            l(2, "Me. I'm more confident with spreadsheets, and Mia is better at writing, so she'll do the report."),
            l(0, "And the deadline is the end of next month, isn't it?"),
            l(1, "Yes, but we want to finish two weeks early so we have time to check everything.")
        ),
        questions = listOf(
            ListeningQuestion(GAP, "Target number of responses: ___", listOf("150"), wordLimit = 1, line = 2),
            ListeningQuestion(CHOICE, "They will reach students mainly through", listOf("A the university app"),
                options = listOf("A the university app", "B posters", "C lectures"), line = 4),
            ListeningQuestion(GAP, "The survey now takes about ___ minutes", listOf("6"), wordLimit = 1, line = 6),
            ListeningQuestion(MEANING, "The tutor thinks the survey is ___ because it ignores weekends.", listOf("incomplete", "limited", "weak"), line = 7),
            ListeningQuestion(GAP, "They will add a section about ___", listOf("weekends", "weekend"), wordLimit = 1, line = 8),
            ListeningQuestion(CHOICE, "Who will analyse the data?", listOf("B Tom"),
                options = listOf("A Mia", "B Tom", "C Dr Evans"), line = 10),
            ListeningQuestion(GAP, "Mia will write the ___", listOf("report"), wordLimit = 1, line = 10),
            ListeningQuestion(MEANING, "They plan to finish ___ so there is time to check their work.", listOf("early"), line = 12)
        )
    )

    val PART4 = ListeningTest(
        part = 4, title = "Why cities are getting warmer", level = "B2",
        voices = listOf(Voice("Professor Lee", Accent.US)),
        lines = listOf(
            l(0, "Today I want to talk about the urban heat island effect, which simply means that cities are warmer than the countryside around them."),
            l(0, "On a summer night, a large city can be up to seven degrees warmer than nearby farmland."),
            l(0, "The main reason is the materials we build with. Concrete and asphalt absorb heat during the day and release it slowly at night."),
            l(0, "A second cause is the lack of plants. Trees cool the air through a process called evapotranspiration, and cities simply have fewer of them."),
            l(0, "Thirdly, cars, air conditioners and factories produce waste heat, which adds to the problem."),
            l(0, "Why does this matter? Higher night temperatures are linked to poor sleep and, in heatwaves, to serious health risks for older people."),
            l(0, "Cities are responding in several ways. One of the cheapest is painting roofs white, so that they reflect sunlight instead of absorbing it."),
            l(0, "Another is the green roof, where plants are grown on top of buildings. These are more expensive but also reduce flooding."),
            l(0, "Finally, planners are creating more parks, because even a small park can lower the temperature of the streets around it."),
            l(0, "Next week, we'll look at a case study from Singapore.")
        ),
        questions = listOf(
            ListeningQuestion(GAP, "Cities can be up to ___ degrees warmer at night", listOf("7"), wordLimit = 1, line = 1),
            ListeningQuestion(GAP, "Concrete and ___ store heat during the day", listOf("asphalt"), wordLimit = 1, line = 2),
            ListeningQuestion(MEANING, "Trees make the air ___ through evapotranspiration.", listOf("cooler", "cool"), line = 3),
            ListeningQuestion(GAP, "Cars and factories produce waste ___", listOf("heat"), wordLimit = 1, line = 4),
            ListeningQuestion(CHOICE, "Hot nights are linked to", listOf("B poor sleep"),
                options = listOf("A more flooding", "B poor sleep", "C cheaper energy"), line = 5),
            ListeningQuestion(GAP, "A cheap solution: painting roofs ___", listOf("white"), wordLimit = 1, line = 6),
            ListeningQuestion(MEANING, "Green roofs cost more, but they also help to prevent ___.", listOf("flooding", "floods"), line = 7),
            ListeningQuestion(GAP, "Next week's case study: ___", listOf("Singapore"), wordLimit = 1, line = 9)
        )
    )

    val ALL = listOf(PART1, PART2, PART3, PART4)
    fun forPart(part: Int): ListeningTest = ALL.first { it.part == part }
}

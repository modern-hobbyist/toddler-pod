# Why Toddler Pod looks and works the way it does

Toddler Pod is designed around what 2- to 4-year-olds can and can't do yet. Most choices came from watching a 3-year-old use it. This page lines those choices up against published research on young children, and says where the research is thin.

- **Pictures, not words:** children this age can't read, and they're only just learning that a picture stands for a thing.
- **One simple action per control,** because coordinating two things at once is hard before age 5. That's also what keeps her out of parent mode.
- **Lots of choices are fine.** The best toddler study found no "too many options" problem, so the library doesn't need trimming.
- **Repetition is a feature.** The same story again and again helps 3-year-olds learn words, so everything resumes and favorites come first.

## The choices, and the research behind them

| Design choice | Why | Evidence |
|---|---|---|
| **Covers are the only thing she needs to read.** Titles appear small and faint, for grown-ups | Pre-readers can't use words. Children around 2½ to 3 start to understand that a picture stands for a real thing, and pictures that look like the real thing work best | DeLoache's picture studies: understanding emerges around the middle of the third year, helped by resemblance ([DeLoache, *Becoming symbol-minded*](http://matt.colorado.edu/teaching/highcog/fall11/readings/d4.pdf)). Later work found it still shaky at that age ([Toddlers' referential understanding of pictures](https://www.sciencedirect.com/science/article/abs/pii/S0022096509001301)). NN/g sorts ages 3 to 5 as pre-readers and recommends icons with literal meanings ([NN/g young users research](https://www.nngroup.com/reports/topic/young-users/)) |
| **A physical wheel and one big center button,** no touchscreen | Under-5s have limited fine motor control. Big, simple targets need little coordination | NN/g: "children under 5 have limited motor abilities and require very simple physical interactions"; a single big button "required little motor-coordination ability" ([NN/g, physical development](https://www.nngroup.com/articles/children-ux-physical-development/)) |
| **Parent mode needs both volume buttons held for 3 seconds** | The same research, used in reverse: something a toddler can't do makes a good lock | NN/g: designs for under-5s "should not require complex motor coordination such as two-handed use or quick manual actions" ([NN/g](https://www.nngroup.com/articles/children-ux-physical-development/)) |
| **The carousel wraps around,** so there's no end to get stuck at, and no home screen to navigate back to | Fewer places to get lost. Young children tend to keep browsing what's in front of them rather than go back to a home page | NN/g observed 3- to 5-year-olds browsing related content rather than returning home ([NN/g](https://www.nngroup.com/articles/children-ux-physical-development/)) |
| **The whole library is in one row,** with favorites first | Toddlers like having choices and don't get overwhelmed by many | 2½-year-olds chose to choose on 70% of trials, more so with more options (2 to 53), with "no evidence of choice overload" ([Castelo et al., 2023](https://www.frontiersin.org/journals/developmental-psychology/articles/10.3389/fdpys.2023.1317426/full)). Some older work hints at overload when no clear favorite is available ([comparative review](https://www.researchgate.net/publication/352223454_A_Comparative_Perspective_on_the_Paradox_of_Choice)), which favorites-first covers |
| **Every album and book resumes where she left off.** Favorites stay one spin away | Toddlers ask for the same story again and again, and that repetition helps them learn | 3-year-olds learned more new words from the same 3 storybooks read repeatedly than from 9 different ones ([Horst, Parsons & Bryan, 2011](https://www.frontiersin.org/journals/psychology/articles/10.3389/fpsyg.2011.00017/xml/nlm?isPublishedV2=false)). A small study (16 children) |
| **The wheel only highlights a song; the center button plays it.** The highlight slides back after 3 seconds | Fiddling with the wheel is part of the fun, and it should never yank her out of the song she's in | A design choice from watching her use it. No study tested this |
| **No on-screen hints or tutorials** | Children under 3 mostly learn a new gesture from watching an adult, not from in-app prompts. Show her once | Children under 3 could only interpret gesture instructions modeled by an adult. Audio and on-screen demos started working between 3 and 3½. "Visual state changes" (pulsing, wiggling) didn't work at any preschool age ([Hiniker et al., 2015](http://faculty.washington.edu/alexisr/TouchscreenPrompts.pdf)) |
| **A volume cap she can't change** (default 60% of the player's maximum) | Young ears are more sensitive, and kids turn things all the way up | The WHO-ITU safe-listening standard has a separate child mode: 75 dB for 40 hours a week, against 80 dB for adults. It also calls for a parental volume control ([WHO-ITU, 2019](https://www.who.int/publications/i/item/9789241515276)) |

> [!NOTE]
> **What the research doesn't cover.** No study I found compares a physical click wheel with a touchscreen for 3-year-olds. The touchscreen studies disagree with each other, and none tested physical buttons. The click-wheel choice rests on NN/g's motor guidance and on watching her use it.

## Things worth knowing as a parent

- **60% isn't a decibel number.** How loud 60% is depends on the headphones. For the WHO child limit (75 dB), use volume-limited kids' headphones, or lower **Max volume** in parent mode until it sounds quiet at full volume.
- **Show, don't explain.** Under 3, an adult showing her once works better than anything on screen. By about 3½, she'll pick things up on her own.
- **Covers matter more than titles.** A cover with the character she knows on it beats a text-heavy album cover. Put a `cover.jpg` in the folder to replace one.

## Ideas not built yet

Ranked by how much the research supports them. Each is optional: a 3-year-old figured out the current version mostly on her own.

| Idea | Why | Evidence |
|---|---|---|
| **Hide titles in kid mode** (they're already small and faint) | She can't read them, and they draw a grown-up's eye, not hers | Pre-readers can't use text (NN/g age bands). Low priority |
| **A soft click on each wheel step,** like the original iPod | Hearing a response to each movement makes cause and effect clear | Audio starts helping preschoolers between 3 and 3½ (Hiniker et al.). Indirect: that study tested instructions, not feedback sounds |
| **Set the volume cap in decibels for her headphones,** with a sound meter app | Turns "60%" into the WHO child limit | WHO-ITU child mode, 75 dB |
| **Photo covers of real characters or objects** for homemade items | Pictures that look like the real thing are understood earlier | DeLoache: understanding is helped by how closely the picture resembles the thing |

## Sources

- [Design for Kids Based on Their Stage of Physical Development](https://www.nngroup.com/articles/children-ux-physical-development/), Nielsen Norman Group, 2018
- [Young users research reports](https://www.nngroup.com/reports/topic/young-users/), Nielsen Norman Group
- [Touchscreen Prompts for Preschoolers](http://faculty.washington.edu/alexisr/TouchscreenPrompts.pdf), Hiniker et al., IDC 2015 (34 children, ages 2 to 5)
- [More is more: toddlers do not show choice overload](https://www.frontiersin.org/journals/developmental-psychology/articles/10.3389/fdpys.2023.1317426/full), Castelo, Kim & Carlson, 2023 (N = 106 and 52, mean age 2½)
- [Get the Story Straight: contextual repetition promotes word learning from storybooks](https://www.frontiersin.org/journals/psychology/articles/10.3389/fpsyg.2011.00017/xml/nlm?isPublishedV2=false), Horst, Parsons & Bryan, 2011
- [Becoming symbol-minded](http://matt.colorado.edu/teaching/highcog/fall11/readings/d4.pdf), Judy DeLoache
- [Toddlers' referential understanding of pictures](https://www.sciencedirect.com/science/article/abs/pii/S0022096509001301), Journal of Experimental Child Psychology
- [Safe listening devices and systems: a WHO-ITU standard](https://www.who.int/publications/i/item/9789241515276), 2019

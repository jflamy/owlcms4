# GAMX as a Replacement for Sinclair

GAMX has been an official IWF ranking system since May 2026. This page explains how a GAMX score differs from a Sinclair total, and why GAMX replaces Sinclair. For the list of GAMX variants available in OWLCMS and where to select them, see [Scoring Systems](055-ScoringSystems.md).

## An Adjusted Total vs a Score

### Sinclair: an adjusted total

Sinclair fits a curve to world-record totals by body weight, separately for men and women. The athlete's total is multiplied by a coefficient 10^(A·X²), where X = log₁₀(W/b), W is the athlete's body weight, and A and b are fitted constants. Above body weight b (in practice, for superheavyweights) the coefficient is 1.

The result is a fictitious total in kilograms: an estimate of what the athlete would lift if they weighed b kg. The number has no meaning of its own. It can only be compared with other Sinclair totals of the same sex, computed with the same Olympic cycle of coefficients (Sinclair 2020 cannot be compared with Sinclair 2024).
Most on-line calculators use the 2016 release of coefficients that was computed for the 2020 Olympics (Sinclair 2020).

### GAMX: a score

GAMX does not convert the total into kilograms. It tells where the result stands among elite lifters of the same sex and body weight.

**How the common scale works.** Each result is compared with those of World Championship and Olympic competitors of the same sex and body weight. The score reflects how far the result is above or below the median, taking into account how spread out results are at that body weight. Because the field at this level is competitive at all body weights and for both sexes, the same score means the same standing everywhere.

**What 1000 means.** A woman scoring 1000 is at the median of elite women of her body weight: half do better and half do worse. A man scoring 1000 is at the same position among elite men of his body weight. The kilograms lifted differ, but the relative standing is the same.

**What 100 points mean.** 100 points is one standard deviation. A score of 1100 places an athlete at roughly the top 16% of the elite field at their body weight.

**Example.** In the published snatch example, a 58.9 kg woman snatching 95 kg scores 1068, while a 108.3 kg man snatching 177 kg scores 1055. He lifts far more, but she stands slightly higher relative to her peers.

<div style="break-before: page; page-break-before: always;"></div>

## Sinclair vs GAMX

| Sinclair | GAMX |
| --- | --- |
| Rests on a few exceptional records, some of which may reflect doping | Uses the whole field at World Championships and Olympic Games; excludes athletes with anti-doping rule violations |
| Favours some body weights over others (tends to favour lighter women and heavier men). | Accounts for how both the typical result and the range of results change with body weight |
| Must be recalculated as records change | Designed to stay stable without regular updates |
| No common scale for men and women | Scores each athlete against their own sex, on the same points scale |
| Total only | Also scores the snatch and the clean & jerk separately |
| Age adjustment added afterwards | Masters version considers age and body weight together |

### 1. Reference data

- **Sinclair:** World records are one-off performances, and exceptional ones can disproportionately influence the fitted parameters. Some records may also reflect doping.
- **GAMX:** Models the whole field at major championships rather than a single best performance per category. The GAMX data exclude all known and suspected doping cases from 2017 to 2023. The snatch and clean & jerk models start in 2019, when the IWF began partnering with the International Testing Agency (ITA) for its anti-doping program, and also exclude all athletes with anti-doping rule violations in IWF and ITA sanction records.

### 2. Body weight bias

- **Sinclair:** Tends to favour lighter women and heavier men. Some analyses go further and claim that lighter categories are favoured for both genders.  Sinclair adjusts only a central curve.
- **GAMX:** Scores how exceptional a performance is among elite lifters of the same sex and body weight. By comparing like with like, GAMX minimizes body weight bias. It uses a GAMLSS model (Box-Cox Cole-Green distribution) to account for differences in the median, spread and asymmetry of performances at each body weight.

### 3. Stability over time

- **Sinclair:** Coefficients are re-estimated every Olympic cycle to follow new world records, so the same performance scores differently from one cycle to the next.
- **GAMX:** The authors applied the scoring to results going back to 2000. For seniors (total, 2000 to 2023), the average score stayed within a 100-point band since 2000, and within a 40-point band since 2010, with only a slight narrowing in the spread of scores. Masters scores were similarly checked from 2000 to 2025. The authors do not expect a need for regular updates, but will continue to monitor new results, especially for the lightest and heaviest athletes.

### 4. Men and women

- **Sinclair:** Has separate coefficients for men and women, but a woman's Sinclair total cannot be compared with a man's.
- **GAMX:** The GAMX tables estimate how exceptional a performance is relative to a reference group of elite lifters of the same sex and body weight. GAMX reports that relative standing in points on the same scale for men and women (points = 1000 + 100 × z-score).

### 5. Age

- **Sinclair:** The standard formula adjusts for body weight but not for age.
  - **Masters:** The Masters formula assumes that performance declines with age by the same percentage at every body weight. Yet 60-year-old men typically lift about 24% less than 40-year-olds at 60 kg and 28% less at 100 kg. QMasters has the same limitation.
  - **Youth:** Some federations use the Sinclair formula for young lifters. But senior world records are a questionable benchmark for children and teenagers who are still growing. In addition, a 12-year-old and a 16-year-old can weigh the same but have very different muscle mass, so both age and body weight must be considered. The [youth scoring tables based on USA Weightlifting results](https://osf.io/685b3/wiki) accounted for both age and weight but were not used outside the United States.
- **GAMX:** Models age and body weight together, allowing the effect of age to vary with body weight. These models evaluate how exceptional a total is among lifters of the same sex, age and body weight. Three versions use this approach:
  - `GAMX-U` for young lifters aged 7–20,
  - `GAMX-A` for lifters aged 13–40 and
  - `GAMX-M` for Masters.

### 6. Individual lifts

- **Sinclair:** Applies only to the total, as does Q-points.
- **GAMX:** Evaluates how exceptional an individual lift is by comparing it with performances in the same lift by athletes of the same sex and body weight.
  - `GAMX-S` for the snatch and `GAMX-J` for the clean & jerk.
  - `GAMX-SM` and `GAMX-JM` for Masters, taking age into account as well.

## Data Used by GAMX

- **Total (`GAMX`)**: World Championship and Olympic results from 2017 to 2023, excluding athletes with anti-doping rule violations, as in the Q-points work by the same lead author.
- **Snatch and clean & jerk (`GAMX-S`, `GAMX-J`)**: World Championship and Olympic results from 2019 to 2025, excluding athletes with anti-doping rule violations.
- **Masters (`GAMX-M`, `GAMX-SM`, `GAMX-JM`)**: Separate coefficients based on World Masters Championships from 2018 to 2025, checked against 2000 to 2025. A Masters 1000 is the median for Masters athletes, so it is not equivalent to a senior 1000.

<!-- Total data exclusion inferred from Q-points (Huebner et al. 2023, same lead author); Huebner & Cole 2024 abstract is silent and the full text is paywalled -->

## References

- Huebner M, Lei R. *A Unified Ranking Model for Evaluating Snatch and Clean and Jerk Performances Across Body Mass and Sex.* Sports (Basel), 2026. [doi:10.3390/sports14070294](https://doi.org/10.3390/sports14070294)
- Huebner M, Meltzer DE, Bjarnason Á, Perperoglou A. *Comparison of Olympic-Style Weightlifting Performances of Elite Athletes: Scaling Models Account for Body Mass.* Medicine & Science in Sports & Exercise, 2023. [doi:10.1249/mss.0000000000003252](https://doi.org/10.1249/mss.0000000000003252) ([full text](https://www.ovid.com/jnls/acsm-msse/fulltext/10.1249/mss.0000000000003252~comparison-of-olympic-style-weightlifting-performances-of)). The Q-points paper.
- Huebner M, Cole TJ. *Ranking performances of Olympic-style weightlifters adjusted for body mass on the same scale for both sexes: A novel approach.* Journal of Sports Sciences, 2024; 42: 2124–2130. [doi:10.1080/02640414.2024.2423138](https://doi.org/10.1080/02640414.2024.2423138). The GAMX total paper.
- Huebner M, Lei R, Cole TJ. *Comparing Weightlifting Performances of Masters Athletes Across Age, Body Mass, and Sex From 2000 to 2025.* International Journal of Sports Physiology and Performance, 2026. [doi:10.1123/ijspp.2025-0580](https://doi.org/10.1123/ijspp.2025-0580). The GAMX Masters paper.
- Inside the Games. [Weightlifting: the Q-points method](https://www.insidethegames.biz/articles/weightlifting-q-points-method).
<!-- TODO replace with the article's exact title, author and date -->

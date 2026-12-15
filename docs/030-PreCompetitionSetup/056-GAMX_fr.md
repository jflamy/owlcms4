# GAMX en tant que remplacement de Sinclair

Depuis mai 2026, GAMX est le classement officiel de la Fédération internationale d’haltérophilie (IWF). Cette page explique en quoi un pointage GAMX diffère d’un total Sinclair et pourquoi GAMX a remplacé Sinclair.  Le système OWLCMS permet de calculer tous ces coefficients.

## Un total ajusté ou un pointage?

### Sinclair : un total ajusté

La méthode Sinclair consiste à ajuster une courbe aux records du monde du total en fonction du poids corporel, séparément pour les hommes et les femmes. On multiplie le total de l’athlète par un coefficient, 10^(A·X²), où X = log₁₀(W/b). W représente le poids corporel de l’athlète, et A et b sont des constantes déterminées en étudiant les données statistiques. Au-delà de b kg (chez les super-lourds), le coefficient vaut 1.

On obtient un total fictif en kilogrammes, soit une estimation de ce que l’athlète soulèverait à un poids corporel de b kg. Ce chiffre n’a pas de signification en soi. On ne peut le comparer qu’aux totaux Sinclair d’athlètes du même sexe, calculés à l’aide des coefficients du même cycle olympique. On ne peut donc pas comparer un total Sinclair 2020 à un total Sinclair 2024.
La plupart des calculateurs en ligne utilisent les coefficients publiés en 2016 en prévision des Jeux olympiques de 2020 (Sinclair 2020).

### GAMX : un pointage

GAMX ne convertit pas le total en un autre nombre de kilogrammes. Le pointage indique où se situe la performance de l’athlète parmi celles des haltérophiles d’élite du même sexe et du même poids corporel.

**Une échelle commune.** On compare chaque résultat à ceux des athlètes du même sexe et du même poids corporel qui ont participé aux Championnats du monde ou aux Jeux olympiques. Le pointage indique à quel point le résultat se situe au-dessus ou au-dessous de la médiane, compte tenu de la dispersion des résultats à ce poids. Comme la concurrence à ce niveau est forte à tous les poids corporels, tant chez les femmes que chez les hommes, un même pointage correspond à la même position relative dans chaque groupe.

**Que signifie un pointage de 1 000?** Une femme qui obtient 1 000 points se situe à la médiane des haltérophiles féminines d’élite de son poids : la moitié font mieux et l’autre moitié font moins bien. Un homme qui obtient 1 000 points occupe la même position parmi les haltérophiles masculins d’élite de son poids. Les charges soulevées diffèrent, mais la position relative est la même.

**Que représentent 100 points?** Un écart de 100 points correspond à un écart-type. Avec 1 100 points, l’athlète se classe parmi les 16 % les plus performants des haltérophiles d’élite de son sexe et de son poids.

**Exemple.** Dans l’exemple publié pour l’arraché, une femme de 58,9 kg qui arrache 95 kg obtient 1 068 points, tandis qu’un homme de 108,3 kg qui arrache 177 kg en obtient 1 055. Il soulève une charge beaucoup plus lourde, mais elle se classe un peu mieux que lui au sein de son groupe de référence.

<div style="break-before: page; page-break-before: always;"></div>

## Comparaison entre Sinclair et GAMX

| Sinclair | GAMX |
| --- | --- |
| Repose sur quelques records exceptionnels, dont certains pourraient être attribuables au dopage | Tient compte de l’ensemble des athlètes aux Championnats du monde et aux Jeux olympiques, à l’exclusion des athlètes ayant enfreint les règles antidopage |
| Favorise certains poids corporels (notamment les femmes plus légères et les hommes plus lourds) | Tient compte de la façon dont le résultat typique et la dispersion des résultats varient selon le poids corporel |
| Nécessite un nouveau calcul des coefficients à mesure que les records évoluent | Vise à rester stable sans mises à jour régulières |
| N’offre pas d’échelle commune aux hommes et aux femmes | Compare chaque athlète aux athlètes du même sexe, sur une échelle de points commune |
| S’applique uniquement au total | Permet aussi d’évaluer séparément l’arraché et l’épaulé-jeté |
| Applique un facteur de correction pour l’âge après le calcul du total Sinclair | Tient compte à la fois de l’âge et du poids corporel dans la version pour les maîtres |

### 1. Données de référence

- **Sinclair :** Les records du monde sont des performances isolées. Les plus exceptionnelles peuvent avoir une influence disproportionnée sur les paramètres de la courbe. Certains records pourraient aussi être attribuables au dopage.
- **GAMX :** Les modèles tiennent compte des résultats de l’ensemble des athlètes aux grands championnats plutôt que de la seule meilleure performance de chaque catégorie. Les données de GAMX excluent tous les cas de dopage avérés ou soupçonnés de 2017 à 2023. Pour l’arraché et l’épaulé-jeté, les données remontent à 2019, année où l’IWF a commencé à collaborer avec l’Agence de contrôles internationale (ITA) dans le cadre de son programme antidopage.

### 2. Biais lié au poids corporel

- **Sinclair :** La formule tend à favoriser les femmes plus légères et les hommes plus lourds. Certaines analyses vont plus loin et concluent que les catégories plus légères sont avantagées chez les deux sexes. La formule Sinclair n’ajuste qu’une courbe de tendance centrale.
- **GAMX :** Le pointage indique à quel point une performance est exceptionnelle parmi celles des haltérophiles d’élite du même sexe et du même poids corporel. En comparant des athlètes de même profil, GAMX réduit au minimum le biais lié au poids corporel. Le modèle statistique GAMLSS (loi de Box-Cox Cole-Green) tient compte de la façon dont la médiane, la dispersion et l’asymétrie des résultats varient selon le poids corporel.

### 3. Stabilité dans le temps

- **Sinclair :** À chaque cycle olympique, on recalcule les coefficients en fonction des nouveaux records du monde. Une même performance donne donc un total Sinclair différent d’un cycle à l’autre.
- **GAMX :** Les auteurs ont appliqué la méthode à des résultats remontant à l’an 2000. Chez les seniors (total, de 2000 à 2023), l’écart entre les moyennes annuelles les plus élevées et les plus faibles n’a pas dépassé 100 points depuis 2000 et 40 points depuis 2010. La dispersion des pointages n’a que légèrement diminué. Les auteurs ont fait une vérification semblable chez les maîtres pour la période de 2000 à 2025. Ils ne prévoient pas devoir mettre les modèles à jour régulièrement, mais ils continueront de suivre les résultats, particulièrement ceux des athlètes les plus légers et les plus lourds.

### 4. Hommes et femmes

- **Sinclair :** Les coefficients diffèrent selon le sexe, mais on ne peut pas comparer le total Sinclair d’une femme à celui d’un homme.
- **GAMX :** Les tables GAMX permettent d’estimer à quel point une performance est exceptionnelle par rapport à celles d’un groupe de référence composé d’haltérophiles d’élite du même sexe et du même poids corporel. GAMX exprime cette position relative en points sur une échelle commune aux hommes et aux femmes (points = 1 000 + 100 × cote Z).

### 5. Âge

- **Sinclair :** La formule standard tient compte du poids corporel, mais pas de l’âge.
  - **Maîtres :** La formule pour les maîtres suppose que la performance diminue avec l’âge dans la même proportion, quel que soit le poids corporel. Or, à 60 kg de poids corporel, les hommes de 60 ans soulèvent généralement environ 24 % de moins que ceux de 40 ans. À 100 kg, l’écart atteint 28 %. QMasters présente la même limite.
  - **Jeunes :** Certaines fédérations utilisent la formule Sinclair pour les jeunes haltérophiles. Pourtant, les records du monde seniors constituent un point de comparaison discutable pour des enfants et des adolescents en pleine croissance. De plus, deux jeunes de 12 et de 16 ans peuvent peser le même poids, mais avoir une masse musculaire très différente. Il faut donc tenir compte à la fois de l’âge et du poids corporel. Les [tables de pointage pour les jeunes établies à partir des résultats de USA Weightlifting](https://osf.io/685b3/wiki) tenaient compte de ces deux facteurs, mais n’étaient pas utilisées à l’extérieur des États-Unis.
- **GAMX :** Les modèles tiennent compte à la fois de l’âge et du poids corporel, de sorte que l’effet de l’âge peut varier selon le poids. Ils permettent d’évaluer à quel point un total est exceptionnel parmi ceux des haltérophiles du même sexe, du même âge et du même poids corporel. Trois variantes reposent sur cette approche :
  - `GAMX-U` pour les jeunes de 7 à 20 ans;
  - `GAMX-A` pour les athlètes de 13 à 40 ans;
  - `GAMX-M` pour les maîtres.

### 6. Valeurs pour chaque mouvement

- **Sinclair :** La formule s’applique uniquement au total, tout comme la méthode Q-points.
- **GAMX :** Pour évaluer à quel point une performance est exceptionnelle à l’un ou l’autre des deux mouvements, GAMX la compare aux résultats obtenus au même mouvement par des athlètes du même sexe et du même poids corporel.
  - `GAMX-S` pour l’arraché et `GAMX-J` pour l’épaulé-jeté.
  - `GAMX-SM` et `GAMX-JM` pour les maîtres, en tenant compte aussi de l’âge.

## Données utilisées par GAMX

- **Total (`GAMX`)** : Résultats des Championnats du monde et des Jeux olympiques de 2017 à 2023, à l’exclusion des athlètes ayant enfreint les règles antidopage, comme dans l’étude sur les Q-points menée par la même chercheuse principale.
- **Arraché et épaulé-jeté (`GAMX-S`, `GAMX-J`)** : Résultats des Championnats du monde et des Jeux olympiques de 2019 à 2025, à l’exclusion des athlètes ayant enfreint les règles antidopage.
- **Maîtres (`GAMX-M`, `GAMX-SM`, `GAMX-JM`)** : Coefficients distincts établis à partir des résultats des Championnats du monde des maîtres de 2018 à 2025 et vérifiés à l’aide des résultats de 2000 à 2025. Un pointage de 1 000 chez les maîtres correspond à la médiane chez les maîtres. Il n’équivaut donc pas à un pointage de 1 000 chez les seniors.

<!-- L’exclusion de certains résultats pour le total est déduite de l’étude sur les Q-points (Huebner et coll., 2023, même première auteure). Le résumé de Huebner et Cole (2024) n’en fait pas mention et l’accès au texte intégral est payant. -->

## Références

- Huebner M, Lei R. *A Unified Ranking Model for Evaluating Snatch and Clean and Jerk Performances Across Body Mass and Sex.* Sports (Basel), 2026. [doi:10.3390/sports14070294](https://doi.org/10.3390/sports14070294)
- Huebner M, Meltzer DE, Bjarnason Á, Perperoglou A. *Comparison of Olympic-Style Weightlifting Performances of Elite Athletes: Scaling Models Account for Body Mass.* Medicine & Science in Sports & Exercise, 2023. [doi:10.1249/mss.0000000000003252](https://doi.org/10.1249/mss.0000000000003252) ([texte intégral](https://www.ovid.com/jnls/acsm-msse/fulltext/10.1249/mss.0000000000003252~comparison-of-olympic-style-weightlifting-performances-of)). Étude sur les Q-points.
- Huebner M, Cole TJ. *Ranking performances of Olympic-style weightlifters adjusted for body mass on the same scale for both sexes: A novel approach.* Journal of Sports Sciences, 2024; 42: 2124–2130. [doi:10.1080/02640414.2024.2423138](https://doi.org/10.1080/02640414.2024.2423138). Étude sur le pointage GAMX pour le total.
- Huebner M, Lei R, Cole TJ. *Comparing Weightlifting Performances of Masters Athletes Across Age, Body Mass, and Sex From 2000 to 2025.* International Journal of Sports Physiology and Performance, 2026. [doi:10.1123/ijspp.2025-0580](https://doi.org/10.1123/ijspp.2025-0580). Étude sur le pointage GAMX pour les maîtres.
- Inside the Games. [Weightlifting: the Q-points method](https://www.insidethegames.biz/articles/weightlifting-q-points-method).
<!-- TODO Remplacer par le titre exact de l’article, le nom de l’auteur et la date de publication. -->

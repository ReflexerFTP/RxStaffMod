# Curated RxStaff moderation vocabulary: only words that insult or demean a PERSON (Russian only).
# General swearing (interjections, 'нахуй', obscene verbs, body-part words) is deliberately excluded.
# Inflections are explicit Russian paradigms;
# spelling/transliteration/leet variants are handled by the matcher, not counted here.
$ErrorActionPreference = 'Stop'
$words = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
function Add-Word([string]$word) {
    $clean = $word.Trim().ToLowerInvariant().Replace('ё','е')
    if ($clean -match '^[а-яa-z]+$') { [void]$words.Add($clean) }
}
function Add-Phrase([string]$phrase) {
    $clean = ($phrase.Trim().ToLowerInvariant().Replace('ё','е') -replace '\s+',' ')
    if ($clean -match '^[а-яa-z]+( [а-яa-z]+){1,3}$') { [void]$words.Add($clean) }
}
function Forms([string]$stem, [string[]]$endings) { foreach ($ending in $endings) { Add-Word ($stem+$ending) } }
function Noun([string]$nom, [string]$stem, [string]$plural='ы') {
    Add-Word $nom
    Forms $stem @('а','у','ом','е',$plural,'ов','ам','ами','ах')
}

# Animate masculine nouns. Irregular oblique stems are supplied below.
foreach ($word in ('дебил идиот кретин имбецил олигофрен мудак гандон гондон пидор пидорас педераст долбоеб долбаеб долбоящер мудозвон пиздобол пиздабол пустозвон балабол брехун лжун скот урод говнюк говноед говножуй говносос дерьмоед жополиз жопошник еблан ебланоид хуесос хуеплет хуемет спермоглот тупорыл тупоголов пустоголов чмошник дурак идиотик свинтус хам').Split(' ')) {
    Noun $word $word $(if ($word -match '[гкхжчшщ]$') {'и'} else {'ы'})
}
foreach ($pair in @('козел:козл','выродок:выродк','ублюдок:ублюдк','ушлепок:ушлепк','уебок:уебк','выблядок:выблядк','придурок:придурк','недоумок:недоумк','полудурок:полудурк','недоносок:недоноск','отморозок:отморозк','подонок:подонк')) {
    $parts=$pair.Split(':'); Noun $parts[0] $parts[1] $(if($parts[1].EndsWith('к')){'и'}else{'ы'})
}
foreach ($pair in @('засранец:засранц','обосранец:обосранц','подлец:подлец','мерзавец:мерзавц','поганец:поганц')) {
    $parts=$pair.Split(':'); Add-Word $parts[0]; Forms $parts[1] @('а','у','ем','е','ы','ев','ам','ами','ах')
}
foreach ($stem in ('негодя дурале разгильдя распиздя').Split(' ')) { Forms $stem @('й','я','ю','ем','е','и','ев','ям','ями','ях') }
foreach ($stem in ('чмыр хмыр упыр').Split(' ')) { Forms $stem @('ь','я','ю','ем','е','и','ей','ям','ями','ях') }
Add-Word 'дурень'; Forms 'дурн' @('я','ю','ем','е','и','ей','ям','ями','ях')
foreach ($stem in ('дур дебилк идиотк кретинк имбецилк скотин мразот падл шлюх шалав потаскух прошмандовк прошмандовушк мандавошк мандовошк сучк сук овц сволот мудил дылд тупиц дурынд бездарщин ебланк хуесоск пиздоболк гнид блядот блядин сучар').Split(' ')) {
    Forms $stem @('а',$(if($stem -match '[гкхжчшщ]$'){'и'}else{'ы'}),'е','у','ой','ою','','ам','ами','ах')
}
foreach ($stem in ('твар дрян мраз сволоч падал гнил бляд').Split(' ')) { Forms $stem @('ь','и','ью','ей','ям','ями','ях') }
foreach ($word in ('чмо хуйло обоссанец ссыкун ссыкуха обосрыш выблядь').Split(' ')) { Add-Word $word }
Noun 'лох' 'лох' 'и'; Forms 'лошар' @('а','ы','е','у','ой','ою','','ам','ами','ах')

# Adjectives: nominative, oblique cases and plurals; no invented short forms.
foreach ($stem in ('тупорыл тупоголов пустоголов криворук гниломозг безмозгл ебнут мудаковат дебильн имбецильн поган мерзотн паскудн').Split(' ')) {
    if ($stem -match '[гкх]$') { Forms $stem @('ий','ая','ое','ие','ого','ой','ому','им','ую','ою','их','ими','ом') }
    elseif ($stem -match '[жчшщ]$') { Forms $stem @('ий','ая','ее','ие','его','ей','ему','им','ую','ею','их','ими','ем') }
    else { Forms $stem @('ый','ая','ое','ые','ого','ой','ому','ым','ую','ою','ых','ыми','ом') }
}
foreach ($stem in ('идиотск кретинск мудацк пидорск пидорасск ублюдочн долбоебск распиздяйск скотск свинск хамск').Split(' ')) {
    if ($stem.EndsWith('н')) { Forms $stem @('ый','ая','ое','ые','ого','ой','ому','ым','ую','ою','ых','ыми','ом') }
    else { Forms $stem @('ий','ая','ое','ие','ого','ой','ому','им','ую','ою','их','ими','ом') }
}
foreach ($word in ('сукин сукина сукино сукины сукиного сукиному сукиным сукиных сукиными сучий сучья сучье сучьи сучьего сучьей сучьему сучьим сучью сучьих сучьими тупой тупая тупое тупые тупого тупому тупым тупую тупою тупых тупыми тупом туп тупа тупы').Split(' ')) { Add-Word $word }

# Phrases aimed at a person (the matcher supports up to four words).
foreach ($phrase in @('сын шлюхи','сын бляди','сын суки','шлюхин сын','сукин сын')) { Add-Phrase $phrase }


# Remove ambiguous single words and accidental zero-ending fragments from paradigms.
foreach ($word in @('овц','сук','суков','сучк','гнид','шлюх','дур','дебилк','идиотк','кретинк','имбецилк','дурынд','мандавошк','мандовошк','прошмандовк','прошмандовушк','пиздоболк','хуесоск','ебланк','е','еб','скотин','мразот','сволот','ссыкун')) {
    # Valid genitive plurals stay in the lexicon; only unfinished consonant clusters are removed.
    if ($word -match '(к|ц)$' -and $word -notin @('сук')) { [void]$words.Remove($word) }
}
$output = Join-Path $PSScriptRoot '..\src\main\resources\assets\rxgui\chat-insults.txt'
$sorted = [string[]]@($words); [Array]::Sort($sorted,[StringComparer]::Ordinal)
$header = @('# RxStaff curated insult vocabulary (Russian only): words that insult or demean a person.', '# General swearing is excluded. Includes inflected forms; aliases are NOT counted as dictionary words.', '# Generated by tools/build-chat-lexicon.ps1. Local additions are stored separately.')
[IO.File]::WriteAllLines([IO.Path]::GetFullPath($output), @($header)+$sorted, [Text.UTF8Encoding]::new($false))
Write-Output ('Dictionary entries: ' + $words.Count)

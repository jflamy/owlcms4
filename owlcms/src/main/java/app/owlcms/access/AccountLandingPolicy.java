package app.owlcms.access;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Chooses a default destination from explicit role grants, not inherited access. */
public final class AccountLandingPolicy {

	public enum WorkPage {
		HOME, COMPETITION_SUPERVISOR, PREPARATION, REGISTRATION, WEIGHIN, RESULTS,
		LIFTING, ANNOUNCER, SPEAKER, MARSHAL, TIMEKEEPER, TC, JURY_CONTROL,
		REFEREE_NAVIGATION, JURY_NAVIGATION, DISPLAY_NAVIGATION
	}

	/** What the home page is for a login. */
	public enum HomePage {
		GENERAL, JURY_CHAIR, JURY_MEMBER, JURY_CHAIR_AND_MEMBER;

		public boolean isJury() {
			return this != GENERAL;
		}
	}

	private AccountLandingPolicy() {
	}

	/** Accounts that hold only jury roles have a home page of their own; everyone else gets the general home page. */
	public static HomePage homePage(Principal principal) {
		if (principal == null || principal.source() != Principal.AuthSource.ACCOUNT) {
			return HomePage.GENERAL;
		}
		Set<Role> roles = explicitRoles(principal);
		if (roles.equals(Set.of(Role.JURY))) {
			return HomePage.JURY_CHAIR;
		}
		if (roles.equals(Set.of(Role.JURY_MEMBER))) {
			return HomePage.JURY_MEMBER;
		}
		if (roles.equals(Set.of(Role.JURY, Role.JURY_MEMBER))) {
			return HomePage.JURY_CHAIR_AND_MEMBER;
		}
		return HomePage.GENERAL;
	}

	public static Optional<WorkPage> singleWorkPage(Principal principal) {
		if (principal == null || principal.source() != Principal.AuthSource.ACCOUNT) {
			return Optional.empty();
		}
		Set<Role> explicitRoles = explicitRoles(principal);
		if (explicitRoles.size() != 1) {
			return Optional.empty();
		}
		return Optional.of(defaultWorkPage(explicitRoles.iterator().next()));
	}

	private static Set<Role> explicitRoles(Principal principal) {
		return principal.grants().stream().map(grant -> grant.getRole()).collect(Collectors.toSet());
	}

	private static WorkPage defaultWorkPage(Role role) {
		return switch (role) {
			case Role.ADMIN, Role.EXTERNAL, Role.STREAMING, Role.COMPETITION_DIRECTOR, Role.PLATFORM -> WorkPage.HOME;
			// their home page is the jury home, see homePage
			case Role.JURY, Role.JURY_MEMBER -> WorkPage.HOME;
			case Role.COMPETITION_SUPERVISOR -> WorkPage.COMPETITION_SUPERVISOR;
			case Role.PREPARATION -> WorkPage.PREPARATION;
			case Role.REGISTRATION -> WorkPage.REGISTRATION;
			case Role.WEIGHIN -> WorkPage.WEIGHIN;
			case Role.RESULTS -> WorkPage.RESULTS;
			case Role.ANNOUNCER -> WorkPage.ANNOUNCER;
			case Role.SPEAKER -> WorkPage.SPEAKER;
			case Role.MARSHAL -> WorkPage.MARSHAL;
			case Role.TIMEKEEPER -> WorkPage.TIMEKEEPER;
			case Role.TC -> WorkPage.TC;
			case Role.REFEREE -> WorkPage.REFEREE_NAVIGATION;
			case Role.DISPLAYS -> WorkPage.DISPLAY_NAVIGATION;
		};
	}
}
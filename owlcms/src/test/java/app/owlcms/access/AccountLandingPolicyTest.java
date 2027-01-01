package app.owlcms.access;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.Test;

import app.owlcms.access.AccountLandingPolicy.HomePage;
import app.owlcms.access.AccountLandingPolicy.WorkPage;
import app.owlcms.access.Principal.AuthSource;
import app.owlcms.data.account.RoleGrant;

public class AccountLandingPolicyTest {

	private static Principal account(RoleGrant... grants) {
		return new Principal(AuthSource.ACCOUNT, 1L, "user", List.of(grants), "A");
	}

	@Test
	public void singleOperatorGoesDirectlyToItsWorkPage() {
		assertEquals(WorkPage.ANNOUNCER,
		        AccountLandingPolicy.singleWorkPage(account(new RoleGrant(Role.ANNOUNCER, "A"))).orElseThrow());
		assertEquals(WorkPage.REFEREE_NAVIGATION,
		        AccountLandingPolicy.singleWorkPage(account(new RoleGrant(Role.REFEREE, "A"))).orElseThrow());
	}

	@Test
	public void everyGrantableRoleHasItsOwnDefault() {
		Map<Role, WorkPage> defaults = Map.ofEntries(
		        Map.entry(Role.ADMIN, WorkPage.HOME),
		        Map.entry(Role.COMPETITION_SUPERVISOR, WorkPage.COMPETITION_SUPERVISOR),
		        Map.entry(Role.COMPETITION_DIRECTOR, WorkPage.HOME),
		        Map.entry(Role.PREPARATION, WorkPage.PREPARATION),
		        Map.entry(Role.REGISTRATION, WorkPage.REGISTRATION),
		        Map.entry(Role.WEIGHIN, WorkPage.WEIGHIN),
		        Map.entry(Role.RESULTS, WorkPage.RESULTS),
		        Map.entry(Role.PLATFORM, WorkPage.HOME),
		        Map.entry(Role.ANNOUNCER, WorkPage.ANNOUNCER),
		        Map.entry(Role.SPEAKER, WorkPage.SPEAKER),
		        Map.entry(Role.MARSHAL, WorkPage.MARSHAL),
		        Map.entry(Role.TIMEKEEPER, WorkPage.TIMEKEEPER),
		        Map.entry(Role.TC, WorkPage.TC),
		        Map.entry(Role.JURY, WorkPage.HOME),
		        Map.entry(Role.JURY_MEMBER, WorkPage.HOME),
		        Map.entry(Role.REFEREE, WorkPage.REFEREE_NAVIGATION),
		        Map.entry(Role.DISPLAYS, WorkPage.DISPLAY_NAVIGATION),
		        Map.entry(Role.STREAMING, WorkPage.HOME),
		        Map.entry(Role.EXTERNAL, WorkPage.HOME));
		for (Role role : Role.values()) {
			Principal principal = new Principal(AuthSource.ACCOUNT, 1L, "user",
			        List.of(new RoleGrant(role, null)), null);
			assertEquals(role.name(), defaults.get(role), AccountLandingPolicy.singleWorkPage(principal).orElseThrow());
		}
	}

	@Test
	public void multipleExplicitRolesLandAtHomeRatherThanChoosingInheritedAccess() {
		assertTrue(AccountLandingPolicy.singleWorkPage(account(new RoleGrant(Role.ANNOUNCER, "A"),
		        new RoleGrant(Role.TIMEKEEPER, "A"))).isEmpty());
		assertTrue(AccountLandingPolicy.singleWorkPage(account(new RoleGrant(Role.ADMIN, null),
		        new RoleGrant(Role.COMPETITION_SUPERVISOR, null))).isEmpty());
		assertEquals(WorkPage.MARSHAL,
		        AccountLandingPolicy.singleWorkPage(account(new RoleGrant(Role.MARSHAL, "A"))).orElseThrow());
		assertEquals(WorkPage.COMPETITION_SUPERVISOR,
		        AccountLandingPolicy.singleWorkPage(account(new RoleGrant(Role.COMPETITION_SUPERVISOR, null))).orElseThrow());
	}

	@Test
	public void repeatedRoleGrantsDoNotMakeTheDefaultAmbiguous() {
		assertEquals(WorkPage.ANNOUNCER, AccountLandingPolicy.singleWorkPage(account(
		        new RoleGrant(Role.ANNOUNCER, "A"), new RoleGrant(Role.ANNOUNCER, "B"))).orElseThrow());
	}

	@Test
	public void theJuryChairAndTheJuryMembersHaveDifferentHomePages() {
		RoleGrant chair = new RoleGrant(Role.JURY, "A");
		RoleGrant member = new RoleGrant(Role.JURY_MEMBER, "A");
		assertEquals(HomePage.JURY_CHAIR, AccountLandingPolicy.homePage(account(chair)));
		assertEquals(HomePage.JURY_CHAIR,
		        AccountLandingPolicy.homePage(account(chair, new RoleGrant(Role.JURY, "B"))));
		assertEquals(HomePage.JURY_MEMBER, AccountLandingPolicy.homePage(account(member)));
		assertEquals(HomePage.JURY_CHAIR_AND_MEMBER, AccountLandingPolicy.homePage(account(member, chair)));
	}

	@Test
	public void everyoneElseHasTheGeneralHomePage() {
		for (Role role : Role.values()) {
			if (role != Role.JURY && role != Role.JURY_MEMBER) {
				assertEquals(role.name(), HomePage.GENERAL,
				        AccountLandingPolicy.homePage(account(new RoleGrant(role, null))));
			}
		}
		assertEquals(HomePage.GENERAL, AccountLandingPolicy.homePage(
		        account(new RoleGrant(Role.JURY, "A"), new RoleGrant(Role.REFEREE, "A"))));
		assertEquals(HomePage.GENERAL, AccountLandingPolicy.homePage(account()));
		assertEquals(HomePage.GENERAL, AccountLandingPolicy.homePage(null));
		assertEquals(HomePage.GENERAL, AccountLandingPolicy.homePage(Principal.admin(AuthSource.OFFICIALS_PIN)));
		assertEquals(HomePage.GENERAL, AccountLandingPolicy.homePage(new Principal(AuthSource.TOKEN, 1L, "user",
		        List.of(new RoleGrant(Role.JURY, "A")), null, "token")));
	}

	@Test
	public void missingAccountsAndPinPrincipalsHaveNoAccountLanding() {
		assertTrue(AccountLandingPolicy.singleWorkPage(null).isEmpty());
		assertTrue(AccountLandingPolicy.singleWorkPage(account()).isEmpty());
		assertTrue(AccountLandingPolicy.singleWorkPage(Principal.admin(AuthSource.OFFICIALS_PIN)).isEmpty());
	}
}
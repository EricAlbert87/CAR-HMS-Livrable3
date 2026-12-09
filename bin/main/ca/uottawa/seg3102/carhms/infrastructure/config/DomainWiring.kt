package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.application.usecases.*
import ca.uottawa.seg3102.carhms.application.usecases.implementation.*
import ca.uottawa.seg3102.carhms.application.services.*
import ca.uottawa.seg3102.carhms.domain.common.*
import ca.uottawa.seg3102.carhms.domain.hikes.*
import ca.uottawa.seg3102.carhms.domain.identity.*
import ca.uottawa.seg3102.carhms.domain.members.*
import ca.uottawa.seg3102.carhms.domain.notifications.*
import ca.uottawa.seg3102.carhms.domain.registrations.*
import ca.uottawa.seg3102.carhms.domain.reporting.*
import ca.uottawa.seg3102.carhms.domain.trails.*
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class DomainWiring {
    @Bean fun identityFacade(directory: IdentityDirectory) = IdentityFacade(directory)
    @Bean fun memberFacade(repo: MemberRepository, factory: MemberFactory, codes: InvitationCodes, id: IdentityFacade, events: DomainEventPublisher, clock: TimeProvider) = MemberFacade(repo,factory,codes,id,events,clock)
    @Bean fun trailFacade(repo: TrailRepository) = TrailFacade(repo)
    @Bean fun hikeFacade(repo: HikeRepository,factory: HikeFactory,trails: TrailFacade,members: MemberFacade,identity: IdentityFacade,events: DomainEventPublisher,clock: TimeProvider) = HikeFacade(repo,factory,trails,members,identity,events,clock)
    @Bean fun registrationFacade(repo: RegistrationRepository,factory: RegistrationFactory,hikes: HikeFacade,members: MemberFacade,trails: TrailFacade,identity: IdentityFacade,events: DomainEventPublisher,clock: TimeProvider) = RegistrationFacade(repo,factory,hikes,members,trails,identity,events,clock)
    @Bean fun notificationFacade(events: DomainEventPublisher,clock: TimeProvider) = NotificationFacade(events,clock)
    @Bean fun reportingFacade(hikes: HikeRepository,registrations: RegistrationRepository) = ReportingFacade(hikes,registrations)

    @Bean fun browseHikes(hikes: HikeFacade,trails: TrailFacade,registrations: RegistrationFacade,members: MemberFacade,clock: TimeProvider): BrowseHikes = BrowseHikesImpl(hikes,trails,registrations,members,clock)
    @Bean fun registerHiker(members: MemberFacade,credentials: CredentialService): RegisterHiker = RegisterHikerImpl(members,credentials)
    @Bean fun signUpForHike(registrations: RegistrationFacade,members: MemberFacade,email: EmailService,notifications: NotificationFacade): SignUpForHike = SignUpForHikeImpl(registrations,members,email,notifications)
    @Bean fun cancelSignUp(registrations: RegistrationFacade,members: MemberFacade,email: EmailService,notifications: NotificationFacade): CancelSignUp = CancelSignUpImpl(registrations,members,email,notifications)
    @Bean fun updateHiker(members: MemberFacade): UpdateHiker = UpdateHikerImpl(members)
    @Bean fun closeHike(hikes: HikeFacade): CloseHike = CloseHikeImpl(hikes)
    @Bean fun sendHikeReminder(hikes: HikeFacade,registrations: RegistrationFacade,members: MemberFacade,trails: TrailFacade,weather: WeatherService,email: EmailService,notifications: NotificationFacade,clock: TimeProvider): SendHikeReminder = SendHikeReminderImpl(hikes,registrations,members,trails,weather,email,notifications,clock)
    @Bean fun createHike(hikes: HikeFacade): CreateHike = CreateHikeImpl(hikes)
    @Bean fun cancelHike(hikes: HikeFacade,registrations: RegistrationFacade,members: MemberFacade,email: EmailService,notifications: NotificationFacade): CancelHike = CancelHikeImpl(hikes,registrations,members,email,notifications)
}

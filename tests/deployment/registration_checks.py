"""First-admin registration and session checks, restricted to the isolated stack."""

import secrets
import threading
import uuid
from concurrent.futures import ThreadPoolExecutor
from http.cookies import SimpleCookie
from urllib.parse import urlparse

from production_checks import client


def session_cookie(headers):
    cookies = SimpleCookie()
    for header in headers.get_all('Set-Cookie', []):
        cookies.load(header)
    return cookies.get('AG_SESSION')


def attach_loopback_cookie(browser, cookie):
    if urlparse(browser.base).hostname != '127.0.0.1':
        raise AssertionError('Explicit Secure-cookie transport is restricted to isolated loopback checks')
    if cookie is not None:
        browser.headers['Cookie'] = 'AG_SESSION=' + cookie.value


def register_attempt(base, credentials, barrier):
    browser = client(base)
    barrier.wait(timeout=10)
    status, body, headers = browser.call('POST', '/api/admin/register', credentials)
    return {'credentials': credentials, 'browser': browser, 'status': status,
            'body': body, 'headers': headers}


def register_first_admin(base, protect):
    if client(base).json('GET', '/api/admin/setup').get('registrationOpen') is not True:
        raise AssertionError('A new installation must allow first-administrator registration')
    attempts = [{'username': 'Operator_' + uuid.uuid4().hex[:12],
                 'password': 'Install_' + secrets.token_urlsafe(24) + '_9!'} for _ in range(4)]
    for credentials in attempts:
        protect(credentials['password'])
    barrier = threading.Barrier(len(attempts))
    with ThreadPoolExecutor(max_workers=len(attempts)) as executor:
        results = list(executor.map(lambda item: register_attempt(base, item, barrier), attempts))
    if sorted(item['status'] for item in results) != [201, 403, 403, 403]:
        raise AssertionError('Concurrent first registration must create exactly one administrator')
    winner = next(item for item in results if item['status'] == 201)
    if not winner['body'].get('registered') or winner['body'].get('username') != winner['credentials']['username']:
        raise AssertionError('Registration response did not identify the actual winning account')
    protect_register_cookie(winner, protect)
    if winner['browser'].call('GET', '/api/admin/session')[0] != 401:
        raise AssertionError('Registration must not automatically log in the new administrator')
    assert_registration_closed(base, winner['credentials'])
    return winner['credentials'], {'contenders': 4, 'created': 1, 'rejected': 3,
                                   'automaticLogin': False, 'registrationClosed': True}


def protect_register_cookie(winner, protect):
    cookie = session_cookie(winner['headers'])
    if cookie is not None:
        protect(cookie.value)
        attach_loopback_cookie(winner['browser'], cookie)


def assert_registration_closed(base, credentials):
    anonymous = client(base)
    if anonymous.json('GET', '/api/admin/setup').get('registrationOpen') is not False:
        raise AssertionError('Registration must remain closed after the first account is created')
    if anonymous.call('POST', '/api/admin/register', credentials)[0] != 403:
        raise AssertionError('An initialized installation accepted another registration')


def assert_invalid_logins(base, credentials, admin_token, protect):
    incorrect = {**credentials, 'password': credentials['password'] + '-wrong'}
    protect(incorrect['password'])
    if client(base).call('POST', '/api/admin/session', incorrect)[0] != 401:
        raise AssertionError('Wrong administrator password was not rejected')
    if client(base).call('POST', '/api/admin/session', {'token': admin_token})[0] not in (400, 401):
        raise AssertionError('CLI token must not grant browser login')


def assert_password_session(base, credentials, protect):
    browser = client(base)
    login_input = {**credentials, 'username': credentials['username'].swapcase()}
    status, payload, headers = browser.call('POST', '/api/admin/session', login_input)
    if status != 200 or payload.get('authenticated') is not True:
        raise AssertionError('Registered administrator could not log in with the correct password')
    if payload.get('username') != credentials['username'] or not payload.get('csrfToken'):
        raise AssertionError('Login response lacks the administrator identity or CSRF token')
    cookie = session_cookie(headers)
    if cookie is None or not cookie['secure'] or not cookie['httponly']:
        raise AssertionError('Production session cookie lacks Secure/HttpOnly')
    if cookie['samesite'].lower() != 'strict':
        raise AssertionError('Production session cookie lacks SameSite=Strict')
    protect(cookie.value, payload['csrfToken'])
    attach_loopback_cookie(browser, cookie)
    assert_session_csrf(browser, payload)
    return {'secure': True, 'httpOnly': True, 'sameSite': 'Strict',
            'passwordLogin': True, 'csrfEnforced': True, 'logoutRevokesSession': True}


def assert_session_csrf(browser, login):
    session = browser.json('GET', '/api/admin/session')
    if session.get('username') != login['username']:
        raise AssertionError('Session did not preserve the logged-in username')
    if browser.call('DELETE', '/api/admin/session')[0] != 403:
        raise AssertionError('Session mutation without CSRF was accepted')
    browser.headers['X-CSRF-Token'] = login['csrfToken']
    browser.json('DELETE', '/api/admin/session')
    if browser.call('GET', '/api/admin/overview')[0] != 401:
        raise AssertionError('Logout left the prior session authenticated')


def assert_login_rate_limit(base, credentials, protect):
    incorrect = {**credentials, 'password': credentials['password'] + '-wrong'}
    protect(incorrect['password'])
    for attempt in range(5):
        name = credentials['username'].upper() if attempt % 2 else credentials['username'].lower()
        if client(base).call('POST', '/api/admin/session', {**incorrect, 'username': name})[0] != 401:
            raise AssertionError('Each of the first five incorrect passwords must return 401')
    if client(base).call('POST', '/api/admin/session', credentials)[0] != 429:
        raise AssertionError('The sixth sign-in attempt was not rate limited')
    return {'incorrectAttempts': 5, 'incorrectStatus': 401, 'sixthStatus': 429}
